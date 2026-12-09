package me.rerere.rikkahub.data.ai.subagent

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import me.rerere.ai.agent.AgentEvent
import me.rerere.ai.agent.AgentFinishReason
import me.rerere.ai.agent.runAgent
import me.rerere.ai.core.TokenUsage
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.ChatRequestFactory
import me.rerere.rikkahub.data.ai.ChatTurnContext
import me.rerere.rikkahub.data.ai.UsageSource
import me.rerere.rikkahub.data.ai.tools.ChatToolFactory
import me.rerere.rikkahub.data.ai.tools.REQUEST_APPROVAL_TOOL
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.ApprovalMode
import me.rerere.rikkahub.data.model.SubAgent
import me.rerere.rikkahub.data.model.SubAgentApprovalMode
import me.rerere.rikkahub.data.model.SubAgentTaskStatus
import me.rerere.rikkahub.data.repository.SubAgentRepository
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid

private const val TAG = "SubAgentRunner"

/** 一次子代理任务的结果，主助手拿到的就是它 */
data class SubAgentRunResult(
    val status: SubAgentTaskStatus,
    val reply: String,
    val error: String? = null,
) {
    val isSuccess: Boolean get() = status == SubAgentTaskStatus.COMPLETED
}

/** 一次任务累计的 token；[reported] 为 false 表示提供方一直没返回用量 */
class SubAgentUsageCounter {
    var promptTokens: Int = 0
        private set
    var completionTokens: Int = 0
        private set
    var cachedTokens: Int = 0
        private set
    var reported: Boolean = false
        private set

    val total: Int get() = promptTokens + completionTokens

    fun add(usage: TokenUsage) {
        reported = true
        promptTokens += usage.promptTokens
        completionTokens += usage.completionTokens
        cachedTokens += usage.cachedTokens
    }
}

/**
 * 这次的累计用量是不是到了上限。
 *
 * 上限为空表示「不限制」，永远不停；到了或者超过都算到了。
 */
fun exceedsTokenBudget(agent: SubAgent, usedTokens: Int): Boolean {
    val limit = agent.maxTokensPerTask ?: return false
    return usedTokens >= limit
}

/** 任务用完了 token 上限，跑着的循环靠它停下来 */
class SubAgentTokenBudgetExceeded(
    val used: Int,
    val limit: Int,
) : Exception("Token budget reached: $used of $limit tokens.")

/**
 * 子代理的执行器。
 *
 * 子代理跑在和主对话同一套生成循环（[runAgent]）上，只是换成自己的模型、提示词和工具白名单；
 * 拿不到委派工具，所以不会递归。同一个（对话，子代理）的任务串行执行，主对话取消时任务跟着取消。
 */
class SubAgentRunner(
    private val settingsStore: SettingsStore,
    private val chatToolFactory: ChatToolFactory,
    private val chatRequestFactory: ChatRequestFactory,
    private val repository: SubAgentRepository,
    private val progress: SubAgentProgress,
    private val approvalBridge: SubAgentApprovalBridge,
) {
    // 同一个对话里对同一个子代理的调用串行执行；不同子代理之间可以并行
    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun delegate(
        agentId: Uuid,
        conversationId: Uuid,
        task: String,
        mainApprovalMode: ApprovalMode = ApprovalMode.ALWAYS,
    ): SubAgentRunResult {
        val settings = settingsStore.awaitLoaded()
        val agent = settings.subAgents.find { it.id == agentId }
            ?: return SubAgentRunResult(
                status = SubAgentTaskStatus.FAILED,
                reply = "",
                error = "No sub-agent with id $agentId. Call list_sub_agents to see the available ids.",
            )
        if (!agent.enabled) {
            return SubAgentRunResult(
                status = SubAgentTaskStatus.FAILED,
                reply = "",
                error = "Sub-agent \"${agent.name}\" is disabled.",
            )
        }
        if (task.isBlank()) {
            return SubAgentRunResult(
                status = SubAgentTaskStatus.FAILED,
                reply = "",
                error = "The task is empty.",
            )
        }
        val lock = locks.computeIfAbsent("$conversationId|${agent.id}") { Mutex() }
        return lock.withLock { run(agent, settings, conversationId, task.trim(), mainApprovalMode) }
    }

    private suspend fun run(
        agent: SubAgent,
        settings: Settings,
        conversationId: Uuid,
        task: String,
        mainApprovalMode: ApprovalMode,
    ): SubAgentRunResult {
        val taskId = repository.startTask(agent.id, conversationId, task)
        progress.start(agent.id)
        val usage = SubAgentUsageCounter()
        val history = ArrayList<UIMessage>()
        var finalMessage: UIMessage? = null
        var finishReason: AgentFinishReason? = null

        try {
            val model = settings.findModelById(agent.modelId, fallback = settings.chatModelId)
                ?: return fail(
                    taskId = taskId,
                    reason = "The model selected for sub-agent \"${agent.name}\" no longer exists.",
                    usage = usage,
                )
            val provider = model.findProvider(settings.providers)
                ?: return fail(
                    taskId = taskId,
                    reason = "The provider of sub-agent \"${agent.name}\" was removed.",
                    usage = usage,
                )
            val assistant = agent.toAssistant()
            val tools = applySubAgentApproval(
                tools = chatToolFactory.createTools(
                    settings = settings,
                    assistant = assistant,
                    model = model,
                    conversationId = conversationId,
                ),
                agent = agent,
                conversationId = conversationId,
                mainApprovalMode = mainApprovalMode,
                bridge = approvalBridge,
            )
            val turn = ChatTurnContext(
                settings = settings,
                assistant = assistant,
                model = model,
                providerSetting = provider,
                conversationId = conversationId,
                conversationSystemPrompt = null,
                workspaceCwd = null,
                memories = emptyList(),
                tools = tools,
            )
            if (agent.keepContext) {
                history.addAll(trimSubAgentContext(repository.getContext(agent.id, conversationId)))
            }
            history.add(UIMessage.user(task))

            val (request, hooks) = chatRequestFactory.createAgent(
                turn = turn,
                messages = history.toList(),
                processingStatus = MutableStateFlow(null),
                usageSource = UsageSource.SUB_AGENT,
                onUsage = usage::add,
            )
            val maxSteps = agent.maxSteps ?: Int.MAX_VALUE
            val execute: suspend () -> Unit = {
                runAgent(request.copy(maxSteps = maxSteps), hooks)
                    .flowOn(Dispatchers.IO)
                    .collect { event ->
                        when (event) {
                            is AgentEvent.MessageUpdated -> {
                                finalMessage = event.message
                                progress.step(agent.id, event.message.stepCount ?: 0)
                                trackUsage(agent, usage)
                            }

                            is AgentEvent.Finished -> {
                                finalMessage = event.message
                                finishReason = event.reason
                                progress.step(agent.id, event.message.stepCount ?: 0)
                                trackUsage(agent, usage)
                            }

                            is AgentEvent.Retrying -> Unit
                        }
                    }
            }
            // 没设上限就一直跑，取消由调用方的协程负责
            val timeoutMinutes = agent.timeoutMinutes
            if (timeoutMinutes == null) {
                execute()
            } else {
                withTimeout(timeoutMinutes.minutes) { execute() }
            }
        } catch (e: TimeoutCancellationException) {
            return fail(
                taskId = taskId,
                reason = "Sub-agent \"${agent.name}\" timed out after ${agent.timeoutMinutes} minutes.",
                message = finalMessage,
                usage = usage,
            )
        } catch (e: SubAgentTokenBudgetExceeded) {
            // 到了 token 上限：带着已经做出来的部分停下，主助手拿到的是「做到哪了」
            val reply = finalMessage?.toText()?.trim().orEmpty()
            withContext(NonCancellable) {
                persistContext(agent, conversationId, history, finalMessage)
                repository.finishTask(
                    taskId = taskId,
                    status = SubAgentTaskStatus.TOKEN_LIMIT,
                    stepCount = finalMessage?.stepCount ?: 0,
                    reply = reply,
                    error = budgetMessage(agent, e),
                    promptTokens = usage.promptTokens,
                    completionTokens = usage.completionTokens,
                    cachedTokens = usage.cachedTokens,
                    usageReported = usage.reported,
                )
            }
            return SubAgentRunResult(
                status = SubAgentTaskStatus.TOKEN_LIMIT,
                reply = reply,
                error = budgetMessage(agent, e),
            )
        } catch (e: CancellationException) {
            // 主对话被取消：把已经跑出来的部分留下来，再把取消继续抛出去
            withContext(NonCancellable) {
                persistContext(agent, conversationId, history, finalMessage)
                repository.finishTask(
                    taskId = taskId,
                    status = SubAgentTaskStatus.CANCELLED,
                    stepCount = finalMessage?.stepCount ?: 0,
                    reply = finalMessage?.toText()?.trim().orEmpty(),
                    error = null,
                    promptTokens = usage.promptTokens,
                    completionTokens = usage.completionTokens,
                    cachedTokens = usage.cachedTokens,
                    usageReported = usage.reported,
                )
            }
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Sub-agent ${agent.id} failed", e)
            return fail(
                taskId = taskId,
                reason = e.message ?: e.javaClass.simpleName,
                message = finalMessage,
                usage = usage,
            )
        } finally {
            progress.finish(agent.id)
        }

        val message = finalMessage
        val reply = message?.toText()?.trim().orEmpty()
        val status = if (reply.isEmpty()) SubAgentTaskStatus.FAILED else SubAgentTaskStatus.COMPLETED
        val error = when {
            reply.isNotEmpty() -> null
            finishReason is AgentFinishReason.AwaitingApproval ->
                "The task needed approval for a tool the sub-agent cannot run on its own."

            finishReason == AgentFinishReason.StepLimitReached ->
                "The sub-agent reached the step limit (${agent.maxSteps}) without an answer."

            else -> "The sub-agent returned an empty reply."
        }
        persistContext(agent, conversationId, history, message)
        repository.finishTask(
            taskId = taskId,
            status = status,
            stepCount = message?.stepCount ?: 0,
            reply = reply,
            error = error,
            promptTokens = usage.promptTokens,
            completionTokens = usage.completionTokens,
            cachedTokens = usage.cachedTokens,
            usageReported = usage.reported,
        )
        return SubAgentRunResult(status = status, reply = reply, error = error)
    }

    private suspend fun fail(
        taskId: Uuid,
        reason: String,
        message: UIMessage? = null,
        usage: SubAgentUsageCounter = SubAgentUsageCounter(),
    ): SubAgentRunResult {
        repository.finishTask(
            taskId = taskId,
            status = SubAgentTaskStatus.FAILED,
            stepCount = message?.stepCount ?: 0,
            reply = message?.toText()?.trim().orEmpty(),
            error = reason,
            promptTokens = usage.promptTokens,
            completionTokens = usage.completionTokens,
            cachedTokens = usage.cachedTokens,
            usageReported = usage.reported,
        )
        return SubAgentRunResult(status = SubAgentTaskStatus.FAILED, reply = "", error = reason)
    }

    /** 把累计用量推给卡片，顺便看看是不是该停下来了 */
    private fun trackUsage(agent: SubAgent, usage: SubAgentUsageCounter) {
        progress.usage(agent.id, usage.total)
        if (exceedsTokenBudget(agent, usage.total)) {
            throw SubAgentTokenBudgetExceeded(usage.total, agent.maxTokensPerTask ?: 0)
        }
    }

    private fun budgetMessage(agent: SubAgent, e: SubAgentTokenBudgetExceeded): String =
        "Sub-agent \"${agent.name}\" reached its token budget (${e.used} of ${e.limit} tokens) " +
            "and stopped early. The reply above is what it finished before stopping."

    /** 关掉「保留上下文」的子代理不写上下文；开着的把这一轮的任务和回复接在后面 */
    private suspend fun persistContext(
        agent: SubAgent,
        conversationId: Uuid,
        history: List<UIMessage>,
        message: UIMessage?,
    ) {
        if (!agent.keepContext) return
        val context = history + listOfNotNull(message)
        if (context.isEmpty()) return
        repository.saveContext(agent.id, conversationId, trimSubAgentContext(context))
    }
}

/**
 * 按子代理的审批方式包一层工具。
 *
 * - 一次任务一次批准、不打扰：工具原样跑（前者在委派时已经问过）。
 * - 跟随主助手：主助手是「每个都问」时每个工具都先问；是「智能」时给它 request_approval；
 *   「不问」时全部直接跑。
 */
internal fun applySubAgentApproval(
    tools: List<Tool>,
    agent: SubAgent,
    conversationId: Uuid,
    mainApprovalMode: ApprovalMode,
    bridge: SubAgentApprovalBridge,
): List<Tool> = when (agent.approvalMode) {
    SubAgentApprovalMode.ONCE, SubAgentApprovalMode.NEVER -> tools
    SubAgentApprovalMode.FOLLOW -> when (mainApprovalMode) {
        ApprovalMode.NEVER -> tools
        ApprovalMode.SMART -> tools + createSubAgentRequestApprovalTool(agent, conversationId, bridge)
        ApprovalMode.ALWAYS -> tools.map { tool ->
            tool.copy(
                needsApproval = { false },
                execute = { input ->
                    val decision = bridge.request(
                        SubAgentApprovalRequest(
                            id = Uuid.random().toString(),
                            conversationId = conversationId,
                            agentId = agent.id,
                            agentName = agent.name.ifBlank { "sub-agent" },
                            action = tool.name,
                            reason = "",
                        )
                    )
                    if (decision.approved) {
                        tool.execute(input)
                    } else {
                        listOf(
                            UIMessagePart.Text(
                                "[denied by user] ${decision.note.ifBlank { "No reason provided" }}. " +
                                    "Do not run this action again; continue with what you can do."
                            )
                        )
                    }
                },
            )
        }
    }
}

/** 跟随「智能」模式时给子代理的请求批准工具，批准结果来自主对话里的卡片 */
private fun createSubAgentRequestApprovalTool(
    agent: SubAgent,
    conversationId: Uuid,
    bridge: SubAgentApprovalBridge,
): Tool = Tool(
    name = REQUEST_APPROVAL_TOOL,
    description = "Ask the user to approve one action before you take it. Call it before the action, never after.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("action", buildJsonObject {
                    put("type", "string")
                    put("description", "The action you are about to take, in one line")
                })
                put("reason", buildJsonObject {
                    put("type", "string")
                    put("description", "Why this action needs the user's approval")
                })
            },
            required = listOf("action", "reason"),
        )
    },
    execute = { input ->
        val action = input.jsonObject["action"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val reason = input.jsonObject["reason"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val decision = bridge.request(
            SubAgentApprovalRequest(
                id = Uuid.random().toString(),
                conversationId = conversationId,
                agentId = agent.id,
                agentName = agent.name.ifBlank { "sub-agent" },
                action = action,
                reason = reason,
            )
        )
        val text = if (decision.approved) {
            "The user approved this action. Carry it out now."
        } else {
            "[denied by user] ${decision.note.ifBlank { "No reason provided" }}. " +
                "Do not repeat this request; continue with what you can do."
        }
        listOf(UIMessagePart.Text(text))
    },
)

/** 把子代理配置变成一份只用于本次运行的助手配置：独立模型、提示词和工具白名单，且不能再委派 */
private fun SubAgent.toAssistant(): Assistant = Assistant(
    id = id,
    name = name,
    avatar = avatar,
    chatModelId = modelId,
    systemPrompt = buildSubAgentSystemPrompt(this),
    mcpServers = mcpServers,
    localTools = localTools,
    enableWebSearch = enableWebSearch,
    // 子代理不能再委派，否则会自己调自己
    enableSubAgents = false,
    // 审批由 SubAgentRunner 按子代理自己的设置处理，这里先把工具层的审批全部关掉
    approvalMode = ApprovalMode.NEVER,
    // 后台任务不需要流式输出，一次拿完整回复更省事
    streamOutput = false,
)
