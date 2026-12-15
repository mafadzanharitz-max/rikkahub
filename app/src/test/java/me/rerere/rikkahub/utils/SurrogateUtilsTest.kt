package me.rerere.rikkahub.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SurrogateUtilsTest {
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
    fun preservesValidEmojiWhoseLowSurrogateResemblesBackslash() {
        val text = """{"message":"👜"}"""
        assertSame(text, text.replaceLoneSurrogates())
    }
}
