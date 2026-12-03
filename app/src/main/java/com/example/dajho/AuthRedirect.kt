package com.example.dajho

import android.net.Uri

object AuthRedirect {
    val uri: Uri = Uri.parse(AuthUrls.redirect(BuildConfig.AUTH_REDIRECT_URL))
    val scheme: String = requireNotNull(uri.scheme)
    val host: String = requireNotNull(uri.host)
    val path: String? = uri.path?.takeIf { it.isNotBlank() }

    fun isTrusted(uri: Uri): Boolean =
        uri.userInfo==null && uri.port==-1 && (
            uri.scheme==scheme && uri.host==host && uri.encodedAuthority==host && (path==null || uri.path==path) ||
            uri.scheme=="dajho" && uri.encodedAuthority=="confirm" && uri.path.orEmpty() in setOf("","/")
        )
}
