package me.rerere.rikkahub.utils

import okhttp3.HttpUrl

/**
 * Exact HTTPS origins permitted for update metadata and GitHub release asset redirects.
 * Every OkHttp network exchange is checked, not only the initial URL.
 */
internal object UpdaterRedirectPolicy {
    private val allowedHosts = setOf(
        "updates.rikka-ai.com",
        "api.github.com",
        "github.com",
        "release-assets.githubusercontent.com",
        "objects.githubusercontent.com",
    )

    fun isAllowed(url: HttpUrl): Boolean =
        url.isHttps &&
            url.port == 443 &&
            url.username.isEmpty() &&
            url.password.isEmpty() &&
            url.host in allowedHosts
}
