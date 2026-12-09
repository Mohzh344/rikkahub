package me.rerere.rikkahub.data.ai.subagent

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import me.rerere.ai.agent.AgentEvent
import me.rerere.ai.agent.AgentFinishReason
import me.rerere.ai.agent.runAgent
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.ai.ChatRequestFactory
import me.rerere.rikkahub.data.ai.ChatTurnContext
import me.rerere.rikkahub.data.ai.UsageSource
import me.rerere.rikkahub.data.ai.tools.ChatToolFactory
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.SubAgent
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
) {
    // 同一个对话里对同一个子代理的调用串行执行；不同子代理之间可以并行
    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun delegate(agentId: Uuid, conversationId: Uuid, task: String): SubAgentRunResult {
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
        return lock.withLock { run(agent, settings, conversationId, task.trim()) }
    }

    private suspend fun run(
        agent: SubAgent,
        settings: Settings,
        conversationId: Uuid,
        task: String,
    ): SubAgentRunResult {
        val taskId = repository.startTask(agent.id, conversationId, task)
        progress.start(agent.id)
        val history = ArrayList<UIMessage>()
        var finalMessage: UIMessage? = null
        var finishReason: AgentFinishReason? = null

        try {
            val model = settings.findModelById(agent.modelId, fallback = settings.chatModelId)
                ?: return fail(taskId, "The model selected for sub-agent \"${agent.name}\" no longer exists.")
            val provider = model.findProvider(settings.providers)
                ?: return fail(taskId, "The provider of sub-agent \"${agent.name}\" was removed.")
            val assistant = agent.toAssistant()
            val tools = chatToolFactory.createTools(
                settings = settings,
                assistant = assistant,
                model = model,
                conversationId = conversationId,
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
                            }

                            is AgentEvent.Finished -> {
                                finalMessage = event.message
                                finishReason = event.reason
                                progress.step(agent.id, event.message.stepCount ?: 0)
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
                )
            }
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Sub-agent ${agent.id} failed", e)
            return fail(taskId, e.message ?: e.javaClass.simpleName, finalMessage)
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
        )
        return SubAgentRunResult(status = status, reply = reply, error = error)
    }

    private suspend fun fail(
        taskId: Uuid,
        reason: String,
        message: UIMessage? = null,
    ): SubAgentRunResult {
        repository.finishTask(
            taskId = taskId,
            status = SubAgentTaskStatus.FAILED,
            stepCount = message?.stepCount ?: 0,
            reply = message?.toText()?.trim().orEmpty(),
            error = reason,
        )
        return SubAgentRunResult(status = SubAgentTaskStatus.FAILED, reply = "", error = reason)
    }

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
    // 后台任务不需要流式输出，一次拿完整回复更省事
    streamOutput = false,
)
