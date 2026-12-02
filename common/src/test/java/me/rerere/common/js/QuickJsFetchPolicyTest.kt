package me.rerere.common.js

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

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

    @Test
    fun `built in fetch rejects mixed public and private DNS answers`() {
        val publicAddress = InetAddress.getByAddress(byteArrayOf(8, 8, 8, 8))
        val privateAddress = InetAddress.getByAddress(byteArrayOf(10, 0, 0, 1))

        assertThrows(IllegalStateException::class.java) {
            requirePublicFetchAddresses(listOf(publicAddress, privateAddress))
        }
    }

    @Test
    fun `pinned DNS returns only the addresses validated before the request`() {
        val validatedAddress = InetAddress.getByAddress(byteArrayOf(8, 8, 8, 8))
        val dns = pinnedFetchDns("example.com", listOf(validatedAddress))

        assertEquals(listOf(validatedAddress), dns.lookup("EXAMPLE.COM"))
    }

    @Test
    fun `pinned DNS refuses a hostname that was not validated`() {
        val validatedAddress = InetAddress.getByAddress(byteArrayOf(8, 8, 8, 8))
        val dns = pinnedFetchDns("example.com", listOf(validatedAddress))

        assertThrows(UnknownHostException::class.java) {
            dns.lookup("attacker.example")
        }
    }
}
