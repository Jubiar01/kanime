// Adapted by KAnime from Keiyoushi extensions-source/stub (Apache-2.0).
// See assets/keiyoushi-NOTICE.txt. Host implementations replace the original stubs.
package eu.kanade.tachiyomi.source.online

import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.SourceCookies
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.*
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request

abstract class HttpSource : CatalogueSource {
    protected val network = NetworkHelper(SourceCookies())
    abstract val baseUrl: String
    open fun getHomeUrl() = baseUrl
    open val versionId = 1
    // Generated entry points override id with their catalog constant.
    override val id: Long get() = error("This source does not declare a stable ID")
    // KeiSource looks up this exact field and replaces it in its constructor.
    // Use a writable field so this does not depend on mutating a final Kotlin delegate.
    private var `headers$delegate`: Lazy<Headers> = lazy { headersBuilder().build() }
    val headers: Headers get() = `headers$delegate`.value
    open val client: OkHttpClient get() = network.client
    protected open fun headersBuilder() = Headers.Builder().set("User-Agent", NetworkHelper.USER_AGENT)
    open suspend fun getImageUrl(page: Page) = requireNotNull(page.imageUrl)
    protected open fun imageRequest(page: Page): Request =
        Request.Builder().url(requireNotNull(page.imageUrl)).headers(headers).build()
    // Dispatch through the extension's protected override, including its request tags.
    internal fun pageRequest(page: Page): Request = imageRequest(page)
    abstract fun getMangaUrl(manga: SManga): String
    abstract fun getChapterUrl(chapter: SChapter): String
}
