package me.rerere.rikkahub.utils

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterRedirectPolicyTest {
    @Test
    fun acceptsOnlyKnownHttpsUpdaterAndGitHubAssetHosts() {
        val allowed = listOf(
            "https://updates.rikka-ai.com/",
            "https://api.github.com/repos/mafadzanharitz-max/rikkahub/releases",
            "https://github.com/mafadzanharitz-max/rikkahub/releases/download/v1/app.apk",
            "https://release-assets.githubusercontent.com/github-production-release-asset/file",
            "https://objects.githubusercontent.com/github-production-release-asset/file",
        )

        allowed.forEach { assertTrue(it, UpdaterRedirectPolicy.isAllowed(it.toHttpUrl())) }
    }

    @Test
    fun rejectsUntrustedSchemesHostsPortsAndUserInfo() {
        val rejected = listOf(
            "http://github.com/owner/repo/releases/download/v1/app.apk",
            "https://github.com.evil.example/owner/repo",
            "https://release-assets.githubusercontent.com.evil.example/file",
            "https://attacker.example/file",
            "https://github.com:8443/owner/repo",
            "https://user@github.com/owner/repo",
            "https://user:password@github.com/owner/repo",
        )

        rejected.forEach { assertFalse(it, UpdaterRedirectPolicy.isAllowed(it.toHttpUrl())) }
    }
}
