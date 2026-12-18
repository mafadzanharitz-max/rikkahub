package me.rerere.oauth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

class OAuthCallbackContractTest {
    private val http = OkHttpClient()

    @Test
    fun duplicateCallbackIsRejectedAfterFirstStateClaim() = runBlocking {
        val server = OAuthLoopbackCallbackServer()
        val session = server.openSession("one-time-state")
        try {
            val pending = async(Dispatchers.IO) { session.awaitCallback(2.seconds) }
            val url = "${session.redirectUri}?code=first-code&state=one-time-state"
            withContext(Dispatchers.IO) {
                http.newCall(Request.Builder().url(url).build()).execute().use {
                    assertEquals(200, it.code)
                }
                http.newCall(Request.Builder().url(url).build()).execute().use {
                    assertEquals(409, it.code)
                }
            }
            assertEquals("first-code", pending.await()?.code)
        } finally {
            session.close()
        }
    }

    @Test
    fun callbackErrorIsDeliveredWithoutAuthorizationCode() = runBlocking {
        val server = OAuthLoopbackCallbackServer()
        val session = server.openSession("error-state")
        try {
            val pending = async(Dispatchers.IO) { session.awaitCallback(2.seconds) }
            withContext(Dispatchers.IO) {
                http.newCall(
                    Request.Builder()
                        .url("${session.redirectUri}?error=access_denied&error_description=user_cancelled&state=error-state")
                        .build()
                ).execute().use { assertEquals(200, it.code) }
            }
            val callback = pending.await()
            assertNull(callback?.code)
            assertEquals("access_denied", callback?.error)
            assertEquals("user_cancelled", callback?.errorDescription)
            assertTrue(callback?.state == "error-state")
        } finally {
            session.close()
        }
    }
}
