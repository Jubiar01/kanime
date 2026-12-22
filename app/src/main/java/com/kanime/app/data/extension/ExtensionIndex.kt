package com.kanime.app.data.extension

import com.google.protobuf.CodedInputStream
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.zip.GZIPInputStream

internal enum class Medium(val label: String, val namespace: String) {
    ANIME("Anime", "animeextension"), MANGA("Manga", "extension");

    private val packagePattern = Regex("""(?:eu\.kanade\.(?:tachiyomi|aniyomi)|aniyomix?|tachiyomix?|mihon)\.$namespace(?:\.[a-zA-Z][a-zA-Z0-9_]*)+""")
    fun accepts(pkg: String): Boolean = pkg.length <= 220 && packagePattern.matches(pkg)
}

internal data class Release(
    val pkg: String, val name: String, val language: String, val version: String,
    val code: Long, val apk: String, val warning: Boolean, val icon: String? = null
)

internal data class Repository(
    val medium: Medium, val url: String, val signer: String, val releases: List<Release>
) {
    val key get() = "$medium|$url"
}

internal fun https(value: String): HttpUrl {
    val url = value.toHttpUrlOrNull()
    require(url != null && url.isHttps && url.username.isEmpty() && url.password.isEmpty() &&
        url.fragment == null && value.length <= 2048) { "Use an HTTPS repository URL without credentials or a fragment." }
    return url
}

internal fun repositoryUrl(input: String): String {
    val value = input.trim()
    if (Regex("""[\w.-]+/[\w.-]+(?:/[\w.-]+)?""").matches(value)) {
        val parts = value.split('/')
        require(parts.none { it == "." || it == ".." })
        return "https://raw.githubusercontent.com/${parts[0]}/${parts[1]}/${parts.getOrNull(2) ?: "repo"}/repo.json"
    }
    val url = https(value)
    require(url.pathSegments.last() in listOf("repo.json", "index.json", "index.min.json", "index.pb")) {
        "Use repo.json, index.json, index.min.json or index.pb."
    }
    return url.toString()
}

internal fun InputStream.limitedBytes(limit: Int): ByteArray {
    val output = ByteArrayOutputStream()
    copyLimited(output, limit)
    return output.toByteArray()
}

internal fun InputStream.copyLimited(
    output: java.io.OutputStream,
    limit: Int,
    onOverflow: () -> Nothing = { throw IllegalArgumentException("Repository response exceeds the size limit.") }
) {
    var remaining = limit
    val block = ByteArray(16384)
    while (true) {
        val n = read(block)
        if (n < 0) return
        remaining -= n
        if (remaining < 0) onOverflow()
        output.write(block, 0, n)
    }
}

private const val MAX_INDEX = 8 * 1024 * 1024

internal object ExtensionIndex {
    private val apkName = Regex("""/?(?:apk/)?[a-zA-Z0-9._+-]+\.apk""")

    fun restored(root: JSONObject): Repository {
        val url = repositoryUrl(root.getString("url"))
        val medium = Medium.valueOf(root.getString("medium"))
        val base = https(url)
        val rows = root.getJSONArray("extensions")
        require(rows.length() in 1..10000)
        val releases = (0 until rows.length()).mapNotNull { parseRelease(rows.getJSONObject(it), medium, base) }
            .distinctBy { it.pkg }
        return Repository(medium, url, root.getString("signingKey"), releases)
    }
    // GitHub shorthand targets repo.json. Many stores publish only one of the other indexes.
    fun fetchRepository(medium: Medium, url: String, fetch: (String) -> ByteArray): Repository {
        val base = https(url)
        val candidates = if (base.query == null) {
            (listOf(url) + listOf("index.pb", "index.min.json", "index.json", "repo.json")
                .map { requireNotNull(base.resolve(it)).toString() }).distinct()
        } else listOf(url)
        for (candidate in candidates) {
            val first = try {
                fetch(candidate)
            } catch (_: FileNotFoundException) {
                continue
            }
            return load(medium, candidate) { if (it == candidate) first else fetch(it) }.copy(url = url)
        }
        error("No extension index found. Check the repository URL and branch.")
    }

    fun load(medium: Medium, address: String, fetch: (String) -> ByteArray): Repository {
        val original = repositoryUrl(address)
        var current = original
        var signer = ""
        var externalList = false
        val seen = mutableSetOf<String>()
        repeat(3) {
            require(seen.add(current)) { "Circular repository link." }
            val base = https(current)
            val bytes = fetch(current)
            require(bytes.size in 1..MAX_INDEX) { "Invalid index size." }
            val data = if (bytes[0] == 0x1f.toByte()) {
                GZIPInputStream(bytes.inputStream()).use { it.limitedBytes(MAX_INDEX) }
            } else bytes
            val first = data.firstOrNull { it.toInt() !in listOf(9, 10, 13, 32) }?.toInt()
            val root = when (first) {
                91 -> JSONObject().put("extensions", JSONArray(data.toString(Charsets.UTF_8)))
                123 -> JSONObject(data.toString(Charsets.UTF_8))
                else -> decodeStore(data, externalList)
            }
            val key = root.optString("signingKey").replace(":", "").lowercase()
            if (key.isNotBlank()) {
                require(key.matches(Regex("[0-9a-f]{64}")) && (signer.isEmpty() || key == signer)) {
                    "Invalid or conflicting signing key."
                }
                signer = key
            }
            val next = listOf("index_v2", "indexV2", "extensionListUrl").firstOrNull {
                !root.isNull(it) && root.optString(it).isNotBlank()
            }
            if (next != null) {
                externalList = next == "extensionListUrl"
                current = https(requireNotNull(base.resolve(root.getString(next))).toString()).toString()
                return@repeat
            }
            val rows = (root.optJSONObject("extensionList") ?: root).optJSONArray("extensions")
                ?: error("This file is not an extension index.")
            require(rows.length() <= 10000) { "Too many extensions." }
            val entries = (0 until rows.length()).mapNotNull { i ->
                rows.optJSONObject(i)?.let { parseRelease(it, medium, base) }
            }.sortedByDescending { it.code }.distinctBy { it.pkg }.sortedBy { it.name.lowercase() }
            require(entries.isNotEmpty()) { "No recognized ${medium.label.lowercase()} extensions in this index." }
            return Repository(medium, original, signer, entries)
        }
        error("Too many linked indexes.")
    }

    private fun parseRelease(item: JSONObject, medium: Medium, base: HttpUrl): Release? {
        val pkg = item.optString("pkg", item.optString("packageName"))
        val version = item.optString("version", item.optString("versionName"))
        val code = item.optLong("code", item.optLong("versionCode"))
        if (!medium.accepts(pkg) || code <= 0 || version.isBlank() || version.length > 64) return null
        val path = item.optJSONObject("resources")?.optString("apkUrl") ?: item.optString("apk")
        val apk = when {
            path.startsWith("https://") -> runCatching { https(path) }.getOrNull()
            apkName.matches(path) -> base.resolve("apk/" + path.substringAfterLast('/'))
            else -> null
        } ?: return null
        val source = item.optJSONArray("sources")?.optJSONObject(0)
        val lang = item.optString("lang", source?.optString("language") ?: "all")
        val name = item.optString("name").removePrefix("Aniyomi: ").removePrefix("Tachiyomi: ").trim()
        val warning = item.optInt("nsfw") != 0 || item.optString("contentWarning").substringAfterLast('_') in
            setOf("NSFW", "MIXED", "2", "3")
        val icon = (item.optJSONObject("resources")?.optString("iconUrl") ?: item.optString("icon"))
            .takeIf { it.isNotBlank() }?.let { runCatching { https(it) }.getOrNull() }
            ?.takeIf { it.host == base.host || it.host == "cdn.jsdelivr.net" && it.encodedPath.startsWith("/gh/") }
        return Release(pkg, name.take(100).ifBlank { pkg }, lang.take(20), version, code, apk.toString(), warning,
            icon?.toString())
    }

    // ExtensionStore wire fields. Decode only metadata needed by the catalog and installer.
    private fun CodedInputStream.fields(consume: CodedInputStream.(Int) -> Boolean) {
        while (true) {
            val tag = readTag()
            if (tag == 0) return
            if (!consume(tag)) require(skipField(tag))
        }
    }

    private fun CodedInputStream.nested() = CodedInputStream.newInstance(readByteArray())
    private fun decodeStore(bytes: ByteArray, external: Boolean): JSONObject {
        val root = JSONObject()
        val rows = JSONArray()
        fun list(input: CodedInputStream) {
            input.fields { tag ->
                if (tag == 10) {
                    require(rows.length() < 10000)
                    rows.put(record(nested()))
                }
                tag == 10
            }
        }
        val input = CodedInputStream.newInstance(bytes)
        if (external) list(input) else input.fields { tag ->
            when (tag) {
                26 -> root.put("signingKey", readStringRequireUtf8())
                810 -> list(nested())
                818 -> root.put("extensionListUrl", readStringRequireUtf8())
                else -> return@fields false
            }
            true
        }
        return root.put("extensions", rows)
    }

    private fun record(input: CodedInputStream): JSONObject {
        val row = JSONObject()
        input.fields { tag ->
            when (tag) {
                10 -> row.put("name", readStringRequireUtf8())
                18 -> row.put("pkg", readStringRequireUtf8())
                26 -> nested().fields { field ->
                    when (field) {
                        10 -> row.put("apk", readStringRequireUtf8())
                        18 -> row.put("icon", readStringRequireUtf8())
                    }
                    field == 10 || field == 18
                }
                40 -> row.put("code", readInt64())
                50 -> row.put("version", readStringRequireUtf8())
                56 -> row.put("contentWarning", readInt32())
                66 -> nested().fields {
                    if (it == 26) {
                        val lang = readStringRequireUtf8()
                        row.put("lang", if (row.optString("lang", lang) == lang) lang else "all")
                    }
                    it == 26
                }
                else -> return@fields false
            }
            true
        }
        return row
    }
}
