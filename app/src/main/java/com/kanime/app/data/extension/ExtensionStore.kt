package com.kanime.app.data.extension

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.AtomicFile
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.kanime.app.data.plugin.AnimeSourcePlugin
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal const val EXT_PREFIX = "ext:"
private fun ByteArray.sha256() = MessageDigest.getInstance("SHA-256").digest(this)
    .joinToString("") { "%02x".format(it) }

internal data class Installed(
    val pkg: String, val version: String, val code: Long, val signer: String,
    val token: String, val path: String, val classes: List<String>
)

private val Installed.trustKey get() = "$pkg:${signer.lowercase()}"

private fun Context.trustFile() = AtomicFile(File(noBackupFilesDir, "extension-trust"))

private fun Context.userTrusted(): Set<String> = runCatching {
    trustFile().openRead().use { it.limitedBytes(64 * 1024) }.toString(Charsets.UTF_8)
        .lines().filter { it.isNotBlank() }.toSet()
}.getOrDefault(emptySet())

private fun Context.saveTrusted(keys: Set<String>) {
    val target = trustFile()
    val stream = target.startWrite()
    try {
        stream.write(keys.joinToString("\n").toByteArray())
        target.finishWrite(stream)
    } catch (e: Exception) {
        target.failWrite(stream)
        throw e
    }
}

internal fun Installed.trustedForAccounts(
    context: Context,
    restricted: Boolean = com.kanime.app.data.anilist.accountsEnabled
) = !restricted || (signer.isNotBlank() &&
    (signer.lowercase() in com.kanime.app.BuildConfig.ANILIST_SIGNERS.split(',') || trustKey in context.userTrusted()))

@Suppress("DEPRECATION")
private val flags = PackageManager.GET_META_DATA or PackageManager.GET_CONFIGURATIONS or
    (if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)

@Suppress("DEPRECATION")
private fun PackageInfo.inspect(medium: Medium): Installed {
    val app = requireNotNull(applicationInfo)
    require(medium.accepts(packageName) && app.enabled) { "Package is disabled or incompatible." }
    val signatures = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else this.signatures
    val signer = requireNotNull(signatures?.singleOrNull()) { "Expected one APK signer." }.toByteArray().sha256()
    val keys = listOf("tachiyomi", "aniyomi", "tachiyomix", "aniyomix", "mihon").map { "$it.${medium.namespace}" }
    val entry = keys.firstNotNullOfOrNull { app.metaData?.getString("$it.class") }
    require(!entry.isNullOrBlank() && reqFeatures.orEmpty().any { it.name in keys }) {
        "Missing ${medium.label} extension feature or entry point."
    }
    val classes = entry.split(';').map { it.trim() }.filter { it.isNotBlank() }
        .map { if (it.startsWith('.')) packageName + it else it }
    require(classes.size in 1..64)
    val code = PackageInfoCompat.getLongVersionCode(this)
    return Installed(packageName, versionName.orEmpty(), code, signer,
        "$signer:$code:$firstInstallTime:$lastUpdateTime", app.sourceDir.orEmpty(), classes)
}

internal fun Context.installed(pkg: String, medium: Medium) =
    packageManager.getPackageInfo(pkg, flags).inspect(medium)

internal data class Row(
    val repo: Repository, val release: Release, val installed: Installed?, val problem: String?, val enabled: Boolean,
    val configurable: Boolean
) {
    val isInstalled get() = installed != null || problem != null
    val hasUpdate get() = problem == null && installed != null && installed.code < release.code
}

private fun Repository.encode(): String {
    val rows = JSONArray()
    releases.forEach {
        rows.put(JSONObject().put("pkg", it.pkg).put("name", it.name).put("version", it.version)
            .put("code", it.code).put("lang", it.language).put("apk", it.apk).put("icon", it.icon)
            .put("nsfw", if (it.warning) 1 else 0))
    }
    return JSONObject().put("url", url).put("medium", medium.name).put("signingKey", signer)
        .put("extensions", rows).toString()
}

// Only the main process owns repository state and approvals. Never save these in plugins.json.
internal class ExtensionStore(context: Context) {
    private val app = context.applicationContext
    private val directory = File(app.noBackupFilesDir, "repositories")
    private val approvals = app.getSharedPreferences("extension_approvals", Context.MODE_PRIVATE)

    private fun file(key: String) = AtomicFile(File(directory, key.toByteArray().sha256() + ".json"))

    // This store lives for one visit to the manager. Returning from the system installer
    // only changes installation state, so keep the already decoded indexes.
    private var cached: List<Repository>? = null
    fun repositories(): List<Repository> {
        cached?.let { return it }
        val list = directory.listFiles().orEmpty().filter { it.extension == "json" }.mapNotNull { file ->
            try {
                val bytes = AtomicFile(file).openRead().use { it.limitedBytes(8 * 1024 * 1024) }
                ExtensionIndex.restored(JSONObject(bytes.toString(Charsets.UTF_8)))
            } catch (_: Exception) {
                null
            }
        }.distinctBy { it.key }.sortedBy { it.key }
        cached = list
        return list
    }

    fun sync(medium: Medium, input: String, previous: Repository? = null) {
        val url = repositoryUrl(input)
        val current = repositories()
        if (previous == null) require(current.none { it.medium == medium && it.url == url }) {
            "Repository already added."
        }
        val repo = ExtensionIndex.fetchRepository(medium, url) { address -> fetch(address, 8 * 1024 * 1024) }
        require(previous == null || previous.signer == repo.signer) { "Repository signing key changed. Refresh rejected." }
        val data = repo.encode().toByteArray()
        require(data.size <= 8 * 1024 * 1024)
        directory.mkdirs()
        val target = file(repo.key)
        val stream = target.startWrite()
        try {
            stream.write(data)
            target.finishWrite(stream)
        } catch (e: Exception) {
            target.failWrite(stream)
            throw e
        }
        cached = (current.filterNot { it.key == repo.key } + repo).sortedBy { it.key }
        if (previous != null) {
            val packages = repo.releases.mapTo(hashSetOf()) { it.pkg }
            revoke(repo.key) { it !in packages }
        }
    }

    private fun revoke(key: String, matches: (String) -> Boolean) {
        approvals.all.keys.forEach { pkg ->
            if (matches(pkg) && approval(pkg)?.optString("repo") == key) disable(pkg)
        }
    }

    fun remove(repo: Repository) {
        revoke(repo.key) { true }
        file(repo.key).delete()
        cached = cached?.filterNot { it.key == repo.key }
    }

    fun rows(repos: List<Repository>): List<Row> {
        if (repos.isEmpty()) return emptyList()
        val packages = app.packageManager.getInstalledApplications(0).mapTo(hashSetOf()) { it.packageName }
        val inspected = mutableMapOf<String, Result<Installed>>()
        return repos.flatMap { repo ->
            repo.releases.map { release ->
                val pkg = release.pkg
                val result = if (pkg in packages) inspected.getOrPut(pkg) {
                    runCatching { app.installed(pkg, repo.medium) }
                } else null
                val item = result?.getOrNull()
                val problem = when {
                    result?.isFailure == true -> "Incompatible installation"
                    item != null && repo.signer.isNotEmpty() && repo.signer != item.signer -> "Signer mismatch"
                    else -> null
                }
                val approval = if (item != null) approval(pkg) else null
                val enabled = item != null && item.trustedForAccounts(app) && approval != null && approval.optString("repo") == repo.key &&
                    approval.optString("token") == item.token
                val sources = approval?.optJSONArray("sources")
                Row(repo, release, item, problem, enabled, enabled && sources != null &&
                    (0 until sources.length()).any { sources.optJSONObject(it)?.optBoolean("settings") == true })
            }
        }
    }

    fun installer(row: Row): Intent {
        val release = row.release
        val dir = File(app.cacheDir, "extensions").apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86400000L }?.forEach { it.delete() }
        val apk = File.createTempFile("extension-", ".apk", dir)
        try {
            fetchBody(release.apk) { input ->
                apk.outputStream().use { output -> input.copyLimited(output, 24 * 1024 * 1024) }
            }
            val archive = app.packageManager.getPackageArchiveInfo(apk.path, flags)?.inspect(row.repo.medium)
                ?: error("Android could not verify this APK.")
            require(archive.pkg == release.pkg && archive.code == release.code && archive.version == release.version) {
                "APK package or version does not match the index."
            }
            require(row.repo.signer.isEmpty() || row.repo.signer == archive.signer) { "Repository signer mismatch." }
            require(row.installed == null || row.installed.signer == archive.signer) { "Update signer mismatch." }
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", apk)
            return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) {
            apk.delete()
            throw e
        }
    }

    fun enable(row: Row) {
        val item = requireNotNull(row.installed)
        require(row.problem == null && app.installed(item.pkg, row.repo.medium) == item)
        val previous = app.userTrusted()
        app.saveTrusted(previous + item.trustKey)
        try {
            val response = invoke(item.pkg, row.repo.medium, item.token, "", "list", null, null)
            val sources = JSONArray(requireNotNull(response.getString("data")))
            require(sources.length() > 0) { "This APK provides no compatible sources." }
            require(app.installed(item.pkg, row.repo.medium) == item) { "Extension changed during setup." }
            val info = JSONObject().put("repo", row.repo.key).put("token", item.token)
                .put("medium", row.repo.medium.name).put("sources", sources)
            approvals.edit().putString(item.pkg, info.toString()).apply()
        } catch (e: Throwable) {
            app.saveTrusted(previous)
            throw e
        }
    }

    fun disable(pkg: String) {
        approvals.edit().remove(pkg).apply()
        runCatching {
            app.saveTrusted(app.userTrusted().filterNot { it.startsWith("$pkg:") }.toSet())
        }
        // Drop cached source instances without loading any classes from the APK.
        runCatching {
            val uri = Uri.parse("content://${app.packageName}.extensions")
            app.contentResolver.acquireUnstableContentProviderClient(uri)?.use {
                it.call("discard", pkg, null)
            }
        }
    }

    private fun approval(pkg: String): JSONObject? = try {
        approvals.getString(pkg, null)?.let { JSONObject(it) }
    } catch (_: Exception) {
        null
    }

    fun sources(): List<AnimeSourcePlugin> = approvals.all.keys.flatMap { pkg ->
        runCatching {
            val info = requireNotNull(approval(pkg))
            require(file(info.getString("repo")).baseFile.exists())
            val medium = Medium.valueOf(info.getString("medium"))
            val item = app.installed(pkg, medium)
            require(item.trustedForAccounts(app))
            require(info.getString("token") == item.token)
            val sources = info.getJSONArray("sources")
            List(sources.length()) {
                val source = sources.getJSONObject(it)
                val id = "$EXT_PREFIX$pkg:${source.getString("id")}"
                AnimeSourcePlugin(id = id, name = "${source.getString("name")} · ${source.getString("lang").uppercase()}",
                    packageName = pkg, version = item.version, installedVersion = item.version, author = "Extension",
                    description = info.getString("repo").substringAfter('|'), isInstalled = true,
                    sourceUrl = "", apkFileName = "", apkSize = "", providerAuthority = id,
                    pluginType = if (medium == Medium.ANIME) "video" else "manga")
            }
        }.getOrDefault(emptyList())
    }.sortedBy { it.name }

    fun call(id: String, method: String, arg: String?, extras: Bundle? = null): Bundle {
        val pkg = id.removePrefix(EXT_PREFIX).substringBefore(':')
        val approved = approval(pkg) ?: throw IOException("Enable the extension in Settings → Content & Discovery → Extensions.")
        if (!file(approved.getString("repo")).baseFile.exists()) throw IOException("Extension repository removed.")
        val token = approved.getString("token")
        val result = invoke(pkg, Medium.valueOf(approved.getString("medium")), token, id.substringAfterLast(':'),
            method, arg, extras)
        if (approval(pkg)?.optString("token") != token) throw IOException("Extension disabled.")
        return result
    }

    private fun invoke(pkg: String, medium: Medium, token: String, source: String, method: String,
                       arg: String?, extras: Bundle?): Bundle {
        val params = (extras ?: Bundle()).apply {
            putString("pkg", pkg)
            putString("medium", medium.name)
            putString("token", token)
            putString("source", source)
        }
        val uri = Uri.parse("content://${app.packageName}.extensions")
        val result = app.contentResolver.acquireUnstableContentProviderClient(uri)?.use { it.call(method, arg, params) }
            ?: throw IOException("Extension process unavailable.")
        result.getString("error")?.let { throw IOException(it) }
        result.unpackLargeResponse()
        return result
    }

    companion object {
        private val client = OkHttpClient.Builder().callTimeout(45, TimeUnit.SECONDS).followSslRedirects(false).build()

        private fun fetch(url: String, limit: Int) = fetchBody(url) { it.limitedBytes(limit) }

        private fun <T> fetchBody(url: String, read: (java.io.InputStream) -> T): T {
            val request = Request.Builder().url(https(url)).build()
            return client.newCall(request).execute().use {
                if (it.code == 404) throw FileNotFoundException("Index or APK not found on ${it.request.url.host}.")
                if (!it.isSuccessful) throw IOException("HTTP ${it.code} from ${it.request.url.host}")
                read(it.body.byteStream())
            }
        }
    }
}
