package me.rerere.rikkahub.utils

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SurrogateUtilsTest {
    private val json = Json

    private fun simulateSqliteRoundTrip(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i].code
            if (c in 0xD800..0xDFFF && i + 1 < text.length) {
                val c2 = text[i + 1].code
                val cp = (c2 and 0x3FF) + ((c and 0x3F) shl 10) + (((c and 0x3C0) + 0x40) shl 10)
                out.appendCodePoint(cp)
                i += 2
            } else {
                out.append(text[i])
                i++
            }
        }
        return out.toString()
    }

    @Test
    fun replacesOnlyUnpairedSurrogatesAndPreservesEmoji() {
        assertEquals("left� right 👜 😀 �", "left\uD83D right 👜 😀 \uDC5C".replaceLoneSurrogates())
    }

    @Test
    fun cleanStringReturnsSameInstance() {
        val text = "clean text 👜 😀"
        assertSame(text, text.replaceLoneSurrogates())
    }

    @Test
    fun repairsSingleSwallowedQuoteInJson() {
        val raw = json.encodeToString(listOf("word \"\uD83D\" end"))
        val stored = simulateSqliteRoundTrip(raw)
        assertTrue(stored != raw)
        val repaired = stored.splitSqliteMergedSurrogates()
        assertEquals(listOf("word \"�\" end"), json.decodeFromString<List<String>>(repaired))
    }

    @Test
    fun ambiguousEmojiCandidatesAreNotModified() {
        val text = "[\"valid 👜 and another candidate 😢\"]"
        assertSame(text, text.splitSqliteMergedSurrogates())
    }
}
