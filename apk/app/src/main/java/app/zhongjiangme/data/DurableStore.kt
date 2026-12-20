package app.zhongjiangme.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

object DurableStore {
    private const val HISTORY = "lottery-history.json"
    private const val PICKS = "lottery-picks.json"
    private const val LLM = "llm.enc"
    private const val VAULT = "vault.bin"
    private const val FOLDER = "ZhongJiangMe"
    private val lock = Any()
    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private val scheduleLock = Any()
    private var pendingSync: ScheduledFuture<*>? = null
    @Volatile private var restoring = false
    @Volatile private var app: Context? = null
    @Volatile private var lastSnap: String? = null

    fun attach(context: Context) {
        app = context.applicationContext
    }

    fun restoreIfNeeded(context: Context): Boolean {
        attach(context)
        synchronized(lock) {
            restoring = true
            try {
                migratePlainLlm(context)
                if (!isFresh(context)) return false
                val packed = readPublic(context) ?: readPrivateVault(context) ?: return false
                val snap = runCatching { JSONObject(VaultCrypto.decrypt(context, packed)) }.getOrNull() ?: return false
                applySnapshot(context, snap)
                return true
            } finally {
                restoring = false
            }
        }
    }

    fun sync(context: Context? = app) {
        val ctx = context?.applicationContext ?: return
        if (restoring) return
        synchronized(lock) {
            if (restoring) return
            if (isFresh(ctx) && readPublic(ctx) != null) return
            val snap = snapshot(ctx)
            val raw = snap.toString()
            if (raw == lastSnap) return
            val packed = VaultCrypto.encrypt(ctx, raw)
            writePrivateVault(ctx, packed)
            writePublic(ctx, packed)
            lastSnap = raw
        }
    }

    fun syncAsync(context: Context? = app) {
        val ctx = context?.applicationContext ?: return
        synchronized(scheduleLock) {
            pendingSync?.cancel(false)
            pendingSync = scheduler.schedule({ sync(ctx) }, 280, TimeUnit.MILLISECONDS)
        }
    }

    fun saveLlm(context: Context, plainJson: String) {
        attach(context)
        File(context.filesDir, LLM).writeText(VaultCrypto.encrypt(context, plainJson))
        File(context.filesDir, "lottery-data/llm_config.json").delete()
        sync(context)
    }

    fun loadLlmJson(context: Context): String {
        migratePlainLlm(context)
        val file = File(context.filesDir, LLM)
        if (!file.exists()) return "{}"
        return runCatching { VaultCrypto.decrypt(context, file.readText()) }.getOrDefault("{}")
    }

    private fun isFresh(context: Context): Boolean {
        val history = File(context.filesDir, HISTORY)
        val picks = File(context.filesDir, PICKS)
        val llm = File(context.filesDir, LLM)
        val vault = File(context.filesDir, VAULT)
        val prefs = context.getSharedPreferences("lottery", Context.MODE_PRIVATE)
        return !history.exists() && !picks.exists() && !llm.exists() && !vault.exists() && prefs.all.isEmpty()
    }

    private fun snapshot(context: Context): JSONObject {
        val prefs = context.getSharedPreferences("lottery", Context.MODE_PRIVATE)
        return JSONObject()
            .put("history", readText(File(context.filesDir, HISTORY), "[]"))
            .put("picks", readText(File(context.filesDir, PICKS), "{}"))
            .put("game", prefs.getString("game", "ssq") ?: "ssq")
            .put("palette", prefs.getString("palette", "pine") ?: "pine")
            .put("llm", loadLlmJson(context))
    }

    private fun applySnapshot(context: Context, snap: JSONObject) {
        File(context.filesDir, HISTORY).writeText(snap.optString("history", "[]").ifBlank { "[]" })
        File(context.filesDir, PICKS).writeText(snap.optString("picks", "{}").ifBlank { "{}" })
        context.getSharedPreferences("lottery", Context.MODE_PRIVATE).edit()
            .putString("game", snap.optString("game", "ssq").ifBlank { "ssq" })
            .putString("palette", snap.optString("palette", "pine").ifBlank { "pine" })
            .apply()
        val llm = snap.optString("llm", "{}").ifBlank { "{}" }
        File(context.filesDir, LLM).writeText(VaultCrypto.encrypt(context, llm))
        writePrivateVault(context, VaultCrypto.encrypt(context, snap.toString()))
    }

    private fun migratePlainLlm(context: Context) {
        val plain = File(context.filesDir, "lottery-data/llm_config.json")
        if (!plain.exists()) return
        val text = runCatching { plain.readText() }.getOrNull().orEmpty()
        if (text.isNotBlank() && !File(context.filesDir, LLM).exists()) {
            File(context.filesDir, LLM).writeText(VaultCrypto.encrypt(context, text))
        }
        plain.delete()
    }

    private fun readText(file: File, fallback: String): String {
        if (!file.exists()) return fallback
        return runCatching { file.readText() }.getOrDefault(fallback)
    }

    private fun writePrivateVault(context: Context, packed: String) {
        File(context.filesDir, VAULT).writeText(packed)
    }

    private fun readPrivateVault(context: Context): String? {
        val file = File(context.filesDir, VAULT)
        if (!file.exists()) return null
        return runCatching { file.readText() }.getOrNull()
    }

    private fun writePublic(context: Context, packed: String) {
        writePublicFile(packed)
        if (Build.VERSION.SDK_INT >= 29) writeMediaStore(context, packed)
    }

    private fun readPublic(context: Context): String? {
        readPublicFile()?.let { return it }
        if (Build.VERSION.SDK_INT >= 29) readMediaStore(context)?.let { return it }
        return null
    }

    private fun publicFile(): File {
        val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        return File(File(docs, FOLDER), VAULT)
    }

    private fun writePublicFile(packed: String) {
        runCatching {
            val file = publicFile()
            file.parentFile?.mkdirs()
            file.writeText(packed)
        }
    }

    private fun readPublicFile(): String? {
        return runCatching {
            val file = publicFile()
            if (file.exists()) file.readText() else null
        }.getOrNull()
    }

    private fun writeMediaStore(context: Context, packed: String) {
        runCatching {
            val resolver = context.contentResolver
            val existing = findMediaUri(context)
            val uri = existing ?: resolver.insert(
                MediaStore.Files.getContentUri("external"),
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, VAULT)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/$FOLDER")
                },
            ) ?: return
            resolver.openOutputStream(uri, "wt")?.use { it.write(packed.toByteArray(Charsets.UTF_8)) }
        }
    }

    private fun readMediaStore(context: Context): String? {
        return runCatching {
            val uri = findMediaUri(context) ?: return null
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        }.getOrNull()
    }

    private fun findMediaUri(context: Context): Uri? {
        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?"
        val args = arrayOf(VAULT, Environment.DIRECTORY_DOCUMENTS + "/$FOLDER/")
        resolver.query(collection, projection, selection, args, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                return Uri.withAppendedPath(collection, id.toString())
            }
        }
        resolver.query(
            collection,
            projection,
            "${MediaStore.MediaColumns.DISPLAY_NAME}=?",
            arrayOf(VAULT),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                return Uri.withAppendedPath(collection, id.toString())
            }
        }
        return null
    }
}
