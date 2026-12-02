package me.rerere.common.js

import org.junit.Assert.assertThrows
import org.junit.Test

class QuickJsFetchPolicyTest {
    private val policy = QuickJsFetchPolicy()

    @Test
    fun `built in fetch rejects cleartext HTTP`() {
        assertThrows(IllegalStateException::class.java) {
            validateFetchUrl("http://example.com/path", policy)
        }
    }

    @Test
    fun `built in fetch rejects loopback destinations`() {
        assertThrows(IllegalStateException::class.java) {
            validateFetchUrl("https://127.0.0.1/private", policy)
        }
    }

    @Test
    fun `built in fetch rejects URL credentials`() {
        assertThrows(IllegalStateException::class.java) {
            validateFetchUrl("https://user:password@example.com/path", policy)
        }
    }
}
