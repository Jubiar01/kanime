package eu.kanade.tachiyomi.network

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/** Memory only, scoped to one anime or manga source instance. */
internal class SourceCookies : CookieJar {
    private val saved = mutableListOf<Cookie>()

    @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val now = System.currentTimeMillis()
        cookies.forEach { cookie ->
            saved.removeAll { it.expiresAt <= now ||
                (it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path) }
            if (cookie.expiresAt > now) saved.add(cookie)
            if (saved.size > 128) saved.removeAt(0)
        }
    }

    @Synchronized override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        return saved.filter { it.expiresAt > now && it.matches(url) }.sortedByDescending { it.path.length }
    }
}
