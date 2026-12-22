package com.kanime.app.data.anilist

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.google.gson.Gson
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Exactly one viewer per installation. Session, cache and outbox commit together. */
internal class AccountStore(context: Context) : SQLiteOpenHelper(context,
    File(context.noBackupFilesDir, "anilist.db").absolutePath, null, 1) {
    private val gson = Gson()
    companion object {
        private const val alias = "kanime.anilist.session"

        // An update from an account build to a guest build may retain the old app data.
        fun retainedSession(context: Context): Boolean {
            if (!File(context.noBackupFilesDir, "anilist.db").exists()) return false
            return runCatching {
                KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(alias)
            }.getOrDefault(true)
        }
    }
    private val keys get() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun key(): SecretKey = keys.getKey(alias, null) as? SecretKey ?:
        KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
            generateKey()
        }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE account(viewer INTEGER PRIMARY KEY, profile TEXT, token BLOB)")
        db.execSQL("CREATE TABLE library(viewer INTEGER, media TEXT, entry TEXT, PRIMARY KEY(viewer,media))")
        db.execSQL("CREATE TABLE pending(viewer INTEGER, media TEXT, edit TEXT, PRIMARY KEY(viewer,media))")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun load(): Pair<Account, String>? {
        val db = readableDatabase
        db.rawQuery("SELECT profile,token FROM account", null).use { c ->
            if (!c.moveToFirst()) return null
            val a = gson.fromJson(c.getString(0), Account::class.java)
            val data = c.getBlob(1)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
            cipher.updateAAD(a.viewer.toString().toByteArray())
            val token = cipher.doFinal(data, 12, data.size - 12).decodeToString()
            fun <T> rows(table: String, type: Class<T>) = db.rawQuery(
                "SELECT * FROM $table WHERE viewer=?", arrayOf(a.viewer.toString())
            ).use { cursor ->
                buildMap<String, T> {
                    while (cursor.moveToNext()) put(cursor.getString(1), gson.fromJson(cursor.getString(2), type))
                }
            }
            return a.copy(entries = rows("library", Entry::class.java), queue = rows("pending", Pending::class.java)) to token
        }
    }

    fun save(old: Account, a: Account, newToken: String? = null) {
        require(a.viewer > 0 && (old.viewer == 0 || old.viewer == a.viewer))
        val values = ContentValues().apply {
            put("profile", gson.toJson(a.copy(entries = emptyMap(), queue = emptyMap(), busy = false,
                error = "")))
            if (newToken != null) {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key())
                cipher.updateAAD(a.viewer.toString().toByteArray())
                put("token", cipher.iv + cipher.doFinal(newToken.toByteArray()))
                put("viewer", a.viewer)
            }
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            val viewer = a.viewer.toString()
            if (newToken != null) db.replaceOrThrow("account", null, values)
            else check(db.update("account", values, "viewer=?", arrayOf(viewer)) == 1)
            fun update(table: String, before: Map<String, *>, after: Map<String, *>) {
                if (before === after) return
                for (k in before.keys - after.keys) db.delete(table, "viewer=? AND media=?", arrayOf(viewer, k))
                db.compileStatement("INSERT OR REPLACE INTO $table VALUES(?,?,?)").use { stmt ->
                    stmt.bindLong(1, a.viewer.toLong())
                    after.forEach { (k, value) ->
                        if (before[k] != value) {
                            stmt.bindString(2, k)
                            stmt.bindString(3, gson.toJson(value))
                            stmt.executeInsert()
                        }
                    }
                }
            }
            update("library", old.entries, a.entries)
            update("pending", old.queue, a.queue)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun clear() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            listOf("account", "library", "pending").forEach { db.delete(it, null, null) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        runCatching { keys.deleteEntry(alias) }
    }
}
