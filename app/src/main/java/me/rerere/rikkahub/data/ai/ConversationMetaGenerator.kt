package me.rerere.rikkahub.data.ai

import android.content.Context
import kotlinx.coroutines.CancellationException
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderHttpException
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.resolveModelFallbacks
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.utils.applyPlaceholders
import java.util.Locale

/** 用快速模型生成会话的标题和聊天建议，只负责请求模型，写回会话由调用方处理 */
class ConversationMetaGenerator(
    private val context: Context,
    private val providerManager: ProviderManager,
    private val usageRecorder: UsageRecorder,
) {
    /** 快速模型或它的提供商找不到时抛出异常，提示用户检查设置 */
    suspend fun generateTitle(settings: Settings, conversation: Conversation): String {
        val model = settings.findModelById(settings.fastModelId, ModelType.CHAT)
            ?: throw IllegalStateException(context.getString(R.string.error_fast_model_not_found))
        val provider = model.findProvider(settings.providers)
            ?: throw IllegalStateException(context.getString(R.string.error_fast_model_provider_not_found))
        return generate(
            settings,
            model,
            provider,
            conversation,
            settings.titlePrompt,
            recentMessages = 4,
            UsageSource.TITLE
        )
            .trim()
    }

    /** 没有配置快速模型时返回 null */
    suspend fun generateSuggestions(settings: Settings, conversation: Conversation): List<String>? {
        val model = settings.findModelById(settings.fastModelId, ModelType.CHAT) ?: return null
        val provider = model.findProvider(settings.providers) ?: return null
        return generate(
            settings,
            model,
            provider,
            conversation,
            settings.suggestionPrompt,
            recentMessages = 8,
            UsageSource.SUGGESTION,
        )
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(10)
    }

    private suspend fun generate(
        settings: Settings,
        model: Model,
        provider: ProviderSetting,
        conversation: Conversation,
        prompt: String,
        recentMessages: Int,
        source: UsageSource,
    ): String {
        val usageTag = UsageTag(source, conversation.assistantId, conversation.id)
        val candidates = listOf(provider to model) + resolveModelFallbacks(provider.id, model, settings.providers)
            .map { it.providerSetting to it.model }
        val messages = listOf(
            UIMessage.user(
                prompt.applyPlaceholders(
                    "locale" to Locale.getDefault().displayName,
                    "content" to conversation.currentMessages
                        .takeLast(recentMessages).joinToString("\n\n") { it.summaryAsText(maxLength = 500) },
                )
            ),
        )
        return generateWithProviderFallback(candidates) { candidateProvider, candidateModel ->
            usageRecorder.wrap(
                providerManager.getProviderByType(candidateProvider),
                usageTag,
            ).generateText(
                providerSetting = candidateProvider,
                messages = messages,
                params = backgroundTextGenerationParams(
                    candidateModel,
                    conversation.id,
                    settings.fastModelReasoningLevel,
                ),
            ).message.toText()
        }
    }
}

/** Try the primary model followed by explicitly configured candidates, in resolver order. */
internal suspend fun generateWithProviderFallback(
    candidates: List<Pair<ProviderSetting, Model>>,
    generate: suspend (ProviderSetting, Model) -> String,
): String {
    var lastEligibleError: ProviderHttpException? = null
    for ((providerSetting, model) in candidates) {
        try {
            return generate(providerSetting, model)
        } catch (error: CancellationException) {
            throw error
        } catch (error: ProviderHttpException) {
            if (!error.fallbackEligible) throw error
            lastEligibleError = error
        }
    }
    throw lastEligibleError ?: IllegalStateException("No provider candidates are available")
}
