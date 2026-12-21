package me.rerere.rikkahub.service

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamingUpdateBatcherTest {
    @Test
    fun `streaming text batches at 80ms and flushes the latest full snapshot`(): Unit = runBlocking {
        val batcher = StreamingUpdateBatcher<String>()
        assertEquals("A", batcher.offer("A", 0L))
        assertNull(batcher.offer("AB", 25L))
        assertNull(batcher.offer("ABC", 70L))
        assertEquals("ABC", batcher.flush())
        assertNull(batcher.flush())
        assertEquals("ABCD", batcher.offer("ABCD", 80L))
    }
}
