package com.kanime.app.data.manga

import android.content.Context
import android.os.Bundle
import android.os.ParcelFileDescriptor
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.ImageRequest
import com.kanime.app.data.extension.ExtensionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.Path.Companion.toOkioPath
import java.io.File
import java.io.IOException

// Limit simultaneous Binder calls and memory-heavy transformations in the extension process.
private val pageDownloads = Semaphore(3)

internal fun ExtensionPage.imageRequest(context: Context): ImageRequest =
    ImageRequest.Builder(context)
        .data(this)
        .memoryCacheKey("manga:$sourceId:$batch:$index")
        .fetcherFactory(extensionPageFetcher)
        .build()

private val extensionPageFetcher = Fetcher.Factory<ExtensionPage> { page, options, _ ->
    Fetcher {
        val app = options.context.applicationContext
        var pending: File? = null
        try {
            val file = pageDownloads.withPermit {
                withContext(Dispatchers.IO) {
                    val target = File.createTempFile("reader-", ".tmp", app.cacheDir)
                    pending = target
                    // Only a descriptor crosses Binder. The extension never receives a
                    // filesystem path, and its cookies and signed URLs stay in its process.
                    ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_WRITE_ONLY).use { output ->
                        val params = Bundle().apply {
                            putInt("index", page.index)
                            putParcelable("output", output)
                        }
                        ExtensionStore(app).call(page.sourceId, "getMangaPage", page.batch, params)
                    }
                    if (target.length() == 0L) throw IOException("The source returned an empty page.")
                    target
                }
            }
            val result = SourceFetchResult(
                source = ImageSource(file.toOkioPath(), options.fileSystem,
                    closeable = AutoCloseable { file.delete() }),
                mimeType = null,
                dataSource = DataSource.NETWORK
            )
            pending = null // Coil now owns the file until decoding finishes.
            result
        } finally {
            pending?.delete()
        }
    }
}
