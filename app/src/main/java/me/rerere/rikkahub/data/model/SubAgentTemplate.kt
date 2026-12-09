package me.rerere.rikkahub.data.model

import android.content.Context
import androidx.annotation.StringRes
import me.rerere.rikkahub.R

/**
 * 新建子代理时可以挑的内置模板。
 *
 * 挑完就生成一个普通子代理：名字、图标、说明、提示词、时长和步数都填好，
 * 模型和工具留给用户自己选，之后怎么改都是改这个子代理，模板本身不受影响。
 */
enum class SubAgentTemplate(
    @StringRes val nameRes: Int,
    @StringRes val descriptionRes: Int,
    @StringRes val promptRes: Int,
    val avatar: Avatar,
    val timeoutMinutes: Int,
    val maxSteps: Int,
) {
    RESEARCHER(
        nameRes = R.string.sub_agent_template_researcher_name,
        descriptionRes = R.string.sub_agent_template_researcher_desc,
        promptRes = R.string.sub_agent_template_researcher_prompt,
        avatar = Avatar.Emoji("\uD83D\uDD0E"),
        timeoutMinutes = 10,
        maxSteps = 24,
    ),
    CODE_REVIEWER(
        nameRes = R.string.sub_agent_template_code_reviewer_name,
        descriptionRes = R.string.sub_agent_template_code_reviewer_desc,
        promptRes = R.string.sub_agent_template_code_reviewer_prompt,
        avatar = Avatar.Emoji("\uD83E\uDDEE"),
        timeoutMinutes = 8,
        maxSteps = 20,
    ),
    TRANSLATOR(
        nameRes = R.string.sub_agent_template_translator_name,
        descriptionRes = R.string.sub_agent_template_translator_desc,
        promptRes = R.string.sub_agent_template_translator_prompt,
        avatar = Avatar.Emoji("\uD83C\uDF10"),
        timeoutMinutes = 5,
        maxSteps = 8,
    ),
    SUMMARIZER(
        nameRes = R.string.sub_agent_template_summarizer_name,
        descriptionRes = R.string.sub_agent_template_summarizer_desc,
        promptRes = R.string.sub_agent_template_summarizer_prompt,
        avatar = Avatar.Emoji("\uD83D\uDCDD"),
        timeoutMinutes = 5,
        maxSteps = 8,
    );

    /** 按当前语言取出名字、说明和提示词，生成一个可以随便改的子代理 */
    fun toSubAgent(context: Context): SubAgent = SubAgent(
        name = context.getString(nameRes),
        description = context.getString(descriptionRes),
        prompt = context.getString(promptRes),
        avatar = avatar,
        timeoutMinutes = timeoutMinutes,
        maxSteps = maxSteps,
    )
}
