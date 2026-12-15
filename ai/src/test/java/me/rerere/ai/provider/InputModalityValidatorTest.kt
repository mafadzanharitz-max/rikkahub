package me.rerere.ai.provider

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.assertTrue
import org.junit.Test

class InputModalityValidatorTest {
    @Test
    fun `model modality is checked independently from adapter support`() {
        val message = UIMessage(
            role = MessageRole.USER,
            parts = listOf(UIMessagePart.Video("file:///clip.mp4", mime = "video/mp4")),
        )
        val error = runCatching {
            validateInputModalities(listOf(message), Model(modelId = "text-only"), setOf(Modality.TEXT, Modality.VIDEO))
        }.exceptionOrNull()

        assertTrue(error?.message.orEmpty().contains("Model 'text-only'"))
    }

    @Test
    fun `adapter modality is checked independently from model support`() {
        val message = UIMessage(
            role = MessageRole.USER,
            parts = listOf(UIMessagePart.Audio("file:///voice.wav", mime = "audio/wav")),
        )
        val model = Model(modelId = "audio-model", inputModalities = listOf(Modality.TEXT, Modality.AUDIO))
        val error = runCatching {
            validateInputModalities(listOf(message), model, setOf(Modality.TEXT, Modality.IMAGE))
        }.exceptionOrNull()

        assertTrue(error?.message.orEmpty().contains("Provider adapter"))
    }

    @Test
    fun `assistant generated media is not mistaken for user input`() {
        val message = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(UIMessagePart.Image("file:///generated.png")),
        )
        validateInputModalities(listOf(message), Model(modelId = "text-only"), setOf(Modality.TEXT))
    }

    @Test
    fun `media nested in tool output is validated recursively`() {
        val nested = UIMessagePart.Tool(
            toolCallId = "outer",
            toolName = "outer_tool",
            input = "{}",
            output = listOf(
                UIMessagePart.Tool(
                    toolCallId = "inner",
                    toolName = "inner_tool",
                    input = "{}",
                    output = listOf(UIMessagePart.Image("file:///image.png")),
                ),
            ),
        )
        val message = UIMessage(role = MessageRole.ASSISTANT, parts = listOf(nested))
        val model = Model(inputModalities = listOf(Modality.TEXT, Modality.IMAGE))

        validateInputModalities(listOf(message), model, setOf(Modality.TEXT, Modality.IMAGE))
    }
}
