// Adapted by KAnime from Keiyoushi extensions-source/stub (Apache-2.0).
// See assets/keiyoushi-NOTICE.txt. Host implementations replace the original stubs.
package eu.kanade.tachiyomi.network

import okhttp3.Interceptor
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

class NetworkHelper(cookieJar: CookieJar = CookieJar.NO_COOKIES) {
    companion object {
        const val USER_AGENT = "KAnime-KKeiyoushi/1.0 (Android)"
        fun defaultUserAgentProvider() = USER_AGENT
    }
    val cloudflareClient: OkHttpClient get() = client
    fun defaultUserAgentProvider() = USER_AGENT
    val client = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .callTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(UncaughtExceptionInterceptor())
        .addInterceptor(UserAgentInterceptor())
        .addInterceptor(CloudflareInterceptor())
        .build()
}

// The extension's core checks the names of these application interceptors.
private class UncaughtExceptionInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response = try {
        chain.proceed(chain.request())
    } catch (error: RuntimeException) {
        throw IOException("Extension network request failed", error)
    }
}

private class UserAgentInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        return chain.proceed(if (request.header("User-Agent") != null) request else
            request.newBuilder().header("User-Agent", NetworkHelper.USER_AGENT).build())
    }
}

class SourceRestricted : IOException()

private class CloudflareInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.code in listOf(401, 403, 429) || response.header("cf-mitigated") == "challenge") {
            response.close()
            throw SourceRestricted()
        }
        return response
    }
}
