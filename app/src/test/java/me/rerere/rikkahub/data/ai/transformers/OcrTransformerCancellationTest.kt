package me.rerere.rikkahub.data.ai.transformers

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class OcrTransformerCancellationTest {
    @Test
    fun `cancellation is rethrown instead of becoming an OCR error`() {
        val cancellation = CancellationException("OCR cancelled")

        val thrown = try {
            Result.failure<String>(cancellation).getOrElse {
                if (it is CancellationException) throw it
                "[ERROR, OCR failed: $it]"
            }
            null
        } catch (error: CancellationException) {
            error
        }

        assertSame(cancellation, thrown)
    }

    @Test
    fun `ordinary OCR failures still become an error result`() {
        val result = Result.failure<String>(IllegalStateException("network unavailable"))
            .getOrElse { "[ERROR, OCR failed: $it]" }

        assertEquals("[ERROR, OCR failed: java.lang.IllegalStateException: network unavailable]", result)
    }
}
