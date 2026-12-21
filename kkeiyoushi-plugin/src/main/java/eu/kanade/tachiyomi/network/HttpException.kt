// Adapted by KAnime from Keiyoushi extensions-source/stub (Apache-2.0).
// See assets/keiyoushi-NOTICE.txt. Host implementations replace the original stubs.
package eu.kanade.tachiyomi.network

import okhttp3.Response

class HttpException(val code: Int) : IllegalStateException("HTTP error $code")
