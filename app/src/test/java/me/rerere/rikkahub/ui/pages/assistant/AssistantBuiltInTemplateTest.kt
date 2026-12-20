package me.rerere.rikkahub.ui.pages.assistant

import me.rerere.rikkahub.data.model.Avatar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantBuiltInTemplateTest {
    @Test
    fun createsAllBuiltInTemplatesWithNameAvatarAndPrompt() {
        val templates = listOf(
            AssistantBuiltInTemplate(AssistantBuiltInTemplateId.TRANSLATOR, "Penerjemah & Bahasa", "🌐", "Terjemahkan secara akurat dengan nuansa alami dan bantu pembelajaran bahasa.", "Terjemahan dan bahasa"),
            AssistantBuiltInTemplate(AssistantBuiltInTemplateId.WRITER, "Penulis & Ringkasan", "✍️", "Sunting teks, perbaiki struktur tulisan, dan rangkum poin-poin inti.", "Penyuntingan dan ringkasan"),
            AssistantBuiltInTemplate(AssistantBuiltInTemplateId.RESEARCH, "Riset & Analisis", "🔍", "Lakukan riset terstruktur berbasis sumber, verifikasi fakta, dan sajikan analisis objektif.", "Riset dan analisis"),
        )

        templates.forEach { template ->
            val assistant = createAssistantFromTemplate(template)
            assertEquals(template.name, assistant.name)
            assertEquals(Avatar.Emoji(template.avatarEmoji), assistant.avatar)
            assertTrue(assistant.systemPrompt.isNotBlank())
            assertEquals(template.systemPrompt, assistant.systemPrompt)
        }
    }

    @Test
    fun customTemplateKeepsDefaultNameAvatarAndPromptEmpty() {
        val assistant = createAssistantFromTemplate(
            AssistantBuiltInTemplate(
                id = AssistantBuiltInTemplateId.CUSTOM,
                name = "Kosong / Custom",
                avatarEmoji = "",
                systemPrompt = "",
                description = "Mulai dari awal",
            )
        )

        assertTrue(assistant.name.isEmpty())
        assertEquals(Avatar.Dummy, assistant.avatar)
        assertTrue(assistant.systemPrompt.isEmpty())
    }
}
