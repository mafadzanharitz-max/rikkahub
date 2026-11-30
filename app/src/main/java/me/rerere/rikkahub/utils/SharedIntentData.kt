package me.rerere.rikkahub.utils

import java.net.URI
import java.util.Locale

/**
 * Safely extracts share payload values from untrusted ACTION_SEND / PROCESS_TEXT
 * intents without relying on Bundle's typed getters.
 */
internal object SharedIntentData {
    fun text(value: Any?): String? = (value as? CharSequence)?.toString()

    fun streamUri(value: Any?): String? {
        val raw = value as? String ?: return null
        val parsed = try {
            URI(raw)
        } catch (_: Exception) {
            return null
        }
        return when (parsed.scheme?.lowercase(Locale.ROOT)) {
            "content" -> raw.takeIf { !parsed.rawAuthority.isNullOrBlank() }
            "file" -> raw.takeIf { parsed.path?.startsWith("/") == true }
            else -> null
        }
    }
}
