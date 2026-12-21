package me.rerere.rikkahub.utils

import android.app.Application

import me.rerere.rikkahub.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class AppLocaleTest {
    @Test
    fun `Indonesian selection persists synchronously and loads translated screen resources`(): Unit {
        val previousDefaultLocale = Locale.getDefault()
        try {
            val baseContext = RuntimeEnvironment.getApplication()
            assertEquals("Settings", baseContext.getString(R.string.settings))
            assertTrue(AppLocale.set(baseContext, AppLanguage.INDONESIAN))
            val localized = AppLocale.wrap(baseContext)
            assertEquals(AppLanguage.INDONESIAN, AppLocale.get(localized))
            assertEquals("id", Locale.getDefault().language)
            assertEquals("Pengaturan", localized.getString(R.string.settings))
            assertEquals("Pengaturan Umum", localized.getString(R.string.setting_page_general_settings))
            assertEquals("Riwayat Percakapan", localized.getString(R.string.chat_page_history))
            assertEquals("Cari Pesan", localized.getString(R.string.search_page_title))
            assertEquals("Pengaturan Asisten", localized.getString(R.string.assistant_page_title))
            assertEquals("MCP", localized.getString(R.string.setting_mcp_page_title))
            assertEquals("Mode Debug", localized.getString(R.string.debug_page_title))
            assertEquals("Indonesia", localized.getString(R.string.setting_page_app_language_indonesian))
        } finally {
            Locale.setDefault(previousDefaultLocale)
        }
    }
}
