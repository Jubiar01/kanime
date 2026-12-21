package com.kanime.plugin.kkeiyoushi

import com.google.protobuf.CodedInputStream
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

internal data class Release(val pilot: Pilot, val code: Int, val version: String, val url: String)

internal object Store {
    private const val INDEX = "https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.pb"
    private val client = OkHttpClient.Builder().callTimeout(35, TimeUnit.SECONDS).build()
    @Volatile private var saved: Pair<Long, List<Release>>? = null

    private fun <T> fetch(url: String, read: (java.io.InputStream) -> T): T {
        return client.newCall(Request.Builder().url(url).build()).execute().use {
            if (!it.isSuccessful || !it.request.url.isHttps) throw IOException()
            read(it.body.byteStream())
        }
    }

    fun load(force: Boolean = false): List<Release> {
        val now = android.os.SystemClock.elapsedRealtime()
        saved?.takeIf { !force && now - it.first < 900_000 }?.let { return it.second }
        val releases = fetch(INDEX) { input ->
            GZIPInputStream(input).use { decode(CodedInputStream.newInstance(it)) }
        }
        if (releases.isEmpty()) throw IOException()
        saved = now to releases
        return releases
    }

    // keiyoushi/extensions-source/.github/scripts/index.proto. Skip unknown entries and
    // never let a repository record add an executable package to the pilot allowlist.
    private fun CodedInputStream.fields(read: (Int) -> Boolean) {
        while (true) {
            val tag = readTag()
            if (tag == 0) return
            if (!read(tag)) require(skipField(tag))
        }
    }

    private fun CodedInputStream.message() = CodedInputStream.newInstance(readByteArray())

    internal fun decode(input: CodedInputStream): List<Release> {
        input.setSizeLimit(6 * 1024 * 1024)
        val releases = mutableListOf<Release>()
        var signer = ""
        input.fields { tag ->
            when (tag) {
                26 -> signer = input.readStringRequireUtf8()
                810 -> {
                    val list = input.message()
                    list.fields { field ->
                        if (field == 10) parse(list.message())?.let { releases.add(it) }
                        field == 10
                    }
                }
                else -> return@fields false
            }
            true
        }
        require(signer == STORE_CERT)
        return releases.distinctBy { it.pilot }
    }

    private fun parse(record: CodedInputStream): Release? {
        var pilot: Pilot? = null
        var url = ""
        var code = 0
        var version = ""
        var api = ""
        var warning = 0
        val ids = mutableListOf<Pair<Long, String>>()
        record.fields { tag ->
            when (tag) {
                18 -> {
                    val pkg = record.readStringRequireUtf8()
                    pilot = Pilot.entries.firstOrNull { it.pkg == pkg }
                }
                26 -> {
                    val resources = record.message()
                    resources.fields { t ->
                        if (t == 10) url = resources.readStringRequireUtf8()
                        t == 10
                    }
                }
                34 -> api = record.readStringRequireUtf8()
                40 -> code = record.readInt64().toInt()
                50 -> version = record.readStringRequireUtf8()
                56 -> warning = record.readInt32()
                66 -> {
                    val source = record.message()
                    var id = 0L
                    var lang = ""
                    source.fields sourceField@{ t ->
                        when (t) {
                            8 -> id = source.readInt64()
                            26 -> lang = source.readStringRequireUtf8()
                            else -> return@sourceField false
                        }
                        true
                    }
                    ids.add(id to lang)
                }
                else -> return@fields false
            }
            true
        }
        val p = pilot ?: return null
        if (api != "1.6" || !compatibleVersion(code, version) || (p.sourceId to "en") !in ids) return null
        if (warning != 1 && !(warning == 2 && p.mixed)) return null
        val filename = Regex.escape("tachiyomi-en.${p.slug}-v$version.apk")
        if (!Regex("https://github[.]com/keiyoushi/extensions/releases/download/[a-zA-Z0-9_-]+/$filename").matches(url)) return null
        return Release(p, code, version, url)
    }

    fun download(context: android.content.Context, release: Release): File {
        val dir = File(context.cacheDir, "installer").apply { mkdirs() }
        val file = File(dir, "${release.pilot.slug}-${release.code}.apk")
        try {
            fetch(release.url) { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(16384)
                    var total = 0
                    while (true) {
                        val size = input.read(buffer)
                        if (size < 0) break
                        total += size
                        require(total <= 16 * 1024 * 1024)
                        output.write(buffer, 0, size)
                    }
                }
            }
            val registry = Registry(context)
            val info = context.packageManager.getPackageArchiveInfo(file.path, registry.flags)
                ?: throw PilotFailure("Android could not verify the APK.")
            val item = registry.inspect(release.pilot, info)
            if (item.problem != null || item.code != release.code) throw PilotFailure("Extension verification failed.")
            return file
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }
}
