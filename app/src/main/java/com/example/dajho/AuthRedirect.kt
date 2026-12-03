package com.example.dajho

import android.net.Uri

object AuthRedirect {
    val uri: Uri = Uri.parse(AuthUrls.redirect(BuildConfig.AUTH_REDIRECT_URL))
    val scheme: String = requireNotNull(uri.scheme)
    val host: String = requireNotNull(uri.host)
    val path: String? = uri.path?.takeIf { it.isNotBlank() }

    fun isTrusted(uri: Uri): Boolean =
        uri.scheme == scheme &&
            uri.host == host && uri.userInfo == null && uri.port == this.uri.port &&
            (path == null || uri.path == path)
}
