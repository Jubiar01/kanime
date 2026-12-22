package eu.kanade.tachiyomi.network

import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import rx.Observable
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import kotlin.coroutines.resumeWithException

suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, unused, _ -> unused.close() }
        }
    })
}
suspend fun Call.awaitSuccess(): Response = await().checked()
fun Call.asObservable(): Observable<Response> = Observable.fromCallable { clone().execute() }
fun Call.asObservableSuccess(): Observable<Response> = asObservable().map { it.checked() }

private fun Response.checked(): Response {
    if (isSuccessful) return this
    close()
    throw HttpException(code)
}
