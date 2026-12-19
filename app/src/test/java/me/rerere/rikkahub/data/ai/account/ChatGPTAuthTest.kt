package me.rerere.rikkahub.data.ai.account

import me.rerere.ai.provider.ChatGPTRegistration
import me.rerere.ai.provider.OAuthCredential
import me.rerere.ai.provider.ProviderSetting
import me.rerere.oauth.OAuthHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGPTAuthTest {
    @Test
    fun `new registration uses dynamic client and SIWC authorization contract`() {
        val oauth = OAuthHttpClient(okhttp3.OkHttpClient())
        val request = ChatGPTAuth.authorizationRequest(
            pkce = OAuthHttpClient.Pkce("verifier", "challenge"),
            state = "state",
            nonce = "nonce",
            redirectUri = "http://127.0.0.1:1455/auth/callback",
            clientId = ChatGPTAuth.DYNAMIC_CLIENT_ID,
            hostId = "urn:uuid:123e4567-e89b-42d3-a456-426614174000",
            previous = null,
        )
        val url = oauth.buildAuthorizationUrl(request)
        assertTrue(url.startsWith("https://auth.openai.com/api/accounts/authorize?"))
        assertTrue(url.contains("client_id=dynamic_agent_client"))
        assertTrue(url.contains("agent_name_hint=RikkaHub%20ARMv7"))
        assertTrue(url.contains("ext_agent_host_id=urn%3Auuid%3A"))
        assertTrue(url.contains("nonce=nonce"))
        assertTrue(url.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A1455%2Fauth%2Fcallback"))
        assertTrue(url.contains("resource=https%3A%2F%2Fapi.openai.com%2Fv1"))
        assertTrue(url.contains("chatgpt.tokens.use.direct"))
        assertFalse(url.contains("codex_cli"))
    }

    @Test
    fun `returning registration reuses issued client and sends identity hints`() {
        val oauth = OAuthHttpClient(okhttp3.OkHttpClient())
        val previous = OAuthCredential(
            accessToken = "access",
            oauthClientId = "oaiapp_issued",
            email = "person@example.com",
            idTokenHint = "signed-id-token",
        )
        val url = oauth.buildAuthorizationUrl(
            ChatGPTAuth.authorizationRequest(
                pkce = OAuthHttpClient.Pkce("v", "c"),
                state = "s",
                nonce = "n",
                redirectUri = "http://127.0.0.1:1455/auth/callback",
                clientId = previous.oauthClientId!!,
                hostId = "urn:uuid:123e4567-e89b-42d3-a456-426614174000",
                previous = previous,
                registration = ChatGPTRegistration(
                    clientId = "oaiapp_issued",
                    issuer = ChatGPTAuth.ISSUER,
                    subject = "subject",
                    email = "person@example.com",
                ),
            )
        )
        assertTrue(url.contains("client_id=oaiapp_issued"))
        assertTrue(url.contains("id_token_hint=signed-id-token"))
        assertTrue(url.contains("login_hint=person%40example.com"))
        assertFalse(url.contains("agent_name_hint"))
    }

    @Test
    fun `refresh request uses form encoding issued client and resource without scope`() {
        val request = ChatGPTAuth.refreshRequest("refresh", "oaiapp_issued")
        assertEquals(OAuthHttpClient.TokenEncoding.FORM, request.encoding)
        assertEquals("oaiapp_issued", request.clientId)
        assertEquals(ChatGPTAuth.TOKEN_ENDPOINT, request.tokenEndpoint)
        assertEquals(listOf(ChatGPTAuth.RESOURCE), request.resources)
        assertEquals(null, request.scope)
    }

    @Test
    fun `credential creation requires granted plan use scope and binds identity`() {
        val token = OAuthHttpClient.TokenResponse(
            accessToken = "access",
            refreshToken = "refresh",
            idToken = "id-token",
            expiresIn = 3600,
            scope = "openid profile offline_access resource.invoke chatgpt.tokens.use.direct",
        )
        val identity = ChatGPTAuth.VerifiedIdentity("subject-1", "person@example.com", "id-token")
        val credential = ChatGPTAuth.toCredential(token, identity, null, "oaiapp_issued", now = 1000L)
        assertEquals("oaiapp_issued", credential.oauthClientId)
        assertEquals("subject-1", credential.subject)
        assertEquals("https://auth.openai.com", credential.issuer)
        assertEquals(3_601_000L, credential.expiresAt)
        assertTrue("chatgpt.tokens.use.direct" in credential.grantedScopes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `credential creation rejects missing plan use scope`() {
        ChatGPTAuth.toCredential(
            OAuthHttpClient.TokenResponse(accessToken = "access", scope = "openid profile"),
            ChatGPTAuth.VerifiedIdentity("subject", null, "id"),
            null,
            "oaiapp_issued",
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `credential creation rejects account subject switch`() {
        ChatGPTAuth.toCredential(
            OAuthHttpClient.TokenResponse(
                accessToken = "access",
                scope = "chatgpt.tokens.use.direct",
            ),
            ChatGPTAuth.VerifiedIdentity("new-subject", null, "id"),
            OAuthCredential(
                accessToken = "old",
                oauthClientId = "oaiapp_issued",
                subject = "old-subject",
            ),
            "oaiapp_issued",
        )
    }
    @Test
    fun `stale UI edits preserve signed out registration metadata`() {
        val registration = ChatGPTRegistration(
            clientId = "oaiapp_issued",
            issuer = ChatGPTAuth.ISSUER,
            subject = "verified-subject",
            email = "person@example.com",
        )
        val stored = ProviderSetting.ChatGPT(registration = registration)
        val edited = stored.copy(name = "Renamed", registration = null)
        val merged = edited.preserveCredential(stored) as ProviderSetting.ChatGPT

        assertEquals("Renamed", merged.name)
        assertEquals(registration, merged.registration)
    }

    
    @Test
    fun `identity token verifier validates RSA signature and claims`() {
        val fixture = IdentityTokenFixture()
        val verified = ChatGPTAuth.verifyIdTokenWithJwks(
            fixture.token(),
            fixture.jwks,
            "client-1",
            "nonce-1",
            1_000L,
        )
        assertEquals("subject-1", verified.subject)
        assertEquals("person@example.com", verified.email)
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects a tampered signature`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(
            fixture.token(tamperSignature = true), fixture.jwks, "client-1", "nonce-1", 1_000L,
        )
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects unknown signing key`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(
            fixture.token(kid = "unknown"), fixture.jwks, "client-1", "nonce-1", 1_000L,
        )
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects wrong issuer`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(
            fixture.token(issuer = "https://attacker.example"), fixture.jwks, "client-1", "nonce-1", 1_000L,
        )
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects wrong audience`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(
            fixture.token(audience = "\\\"other-client\\\""), fixture.jwks, "client-1", "nonce-1", 1_000L,
        )
    }

    @Test(expected = Exception::class)
    fun `identity token verifier requires authorized party for multiple audiences`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(
            fixture.token(audience = """["client-1","other"]""", authorizedParty = "other"),
            fixture.jwks, "client-1", "nonce-1", 1_000L,
        )
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects expired token`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(
            fixture.token(expiry = 999L), fixture.jwks, "client-1", "nonce-1", 1_000L,
        )
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects nonce mismatch`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(
            fixture.token(), fixture.jwks, "client-1", "wrong", 1_000L,
        )
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects unsupported algorithm`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(
            fixture.token(algorithm = "none"), fixture.jwks, "client-1", "nonce-1", 1_000L,
        )
    }

    private class IdentityTokenFixture {
        private val keyPair = java.security.KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048)
        }.generateKeyPair()
        private val publicKey = keyPair.public as java.security.interfaces.RSAPublicKey
        private val encoder = java.util.Base64.getUrlEncoder().withoutPadding()
        private fun encode(value: ByteArray) = encoder.encodeToString(value)
        private fun unsigned(value: java.math.BigInteger) =
            value.toByteArray().let { if (it.first() == 0.toByte()) it.copyOfRange(1, it.size) else it }

        val jwks = """{"keys":[{"kty":"RSA","kid":"key-1","n":"${encode(unsigned(publicKey.modulus))}","e":"${encode(unsigned(publicKey.publicExponent))}"}]}"""

        fun token(
            kid: String = "key-1",
            algorithm: String = "RS256",
            issuer: String = ChatGPTAuth.ISSUER,
            audience: String = "\"client-1\"",
            authorizedParty: String? = null,
            expiry: Long = 2_000L,
            tamperSignature: Boolean = false,
        ): String {
            val header = """{"alg":"$algorithm","kid":"$kid"}"""
            val claims = """{"iss":"$issuer","aud":$audience${authorizedParty?.let { ",\"azp\":\"$it\"" } ?: ""},"exp":$expiry,"nonce":"nonce-1","sub":"subject-1","email":"person@example.com"}"""
            val signingInput = "${encode(header.toByteArray())}.${encode(claims.toByteArray())}"
            val signer = java.security.Signature.getInstance("SHA256withRSA").apply {
                initSign(keyPair.private)
                update(signingInput.toByteArray(Charsets.US_ASCII))
            }
            val signature = signer.sign().also { if (tamperSignature) it[0] = (it[0].toInt() xor 1).toByte() }
            return "$signingInput.${encode(signature)}"
        }
    }


    @Test
    fun `only invalid grant is retried once with the issued registration retained`() {
        assertTrue(ChatGPTAuth.shouldRetryAuthorizationCodeExchange("invalid_grant", alreadyRetried = false))
        assertFalse(ChatGPTAuth.shouldRetryAuthorizationCodeExchange("invalid_grant", alreadyRetried = true))
        assertFalse(ChatGPTAuth.shouldRetryAuthorizationCodeExchange("invalid_client", alreadyRetried = false))
        assertFalse(ChatGPTAuth.shouldRetryAuthorizationCodeExchange("invalid_request", alreadyRetried = false))
    }


}
