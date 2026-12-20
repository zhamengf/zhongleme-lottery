package app.zhongjiangme.data

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object LocalEngine {
    private val lock = Any()
    private val ready = CountDownLatch(1)
    private var app: Context? = null
    @Volatile private var started = false

    fun start(context: Context) {
        app = context.applicationContext
        synchronized(lock) {
            if (started) return
            try {
                if (!Python.isStarted()) {
                    Python.start(AndroidPlatform(context))
                }
                val dir = File(context.filesDir, "lottery-data")
                dir.mkdirs()
                for (name in listOf("ssq.csv", "dlt.csv")) {
                    val dest = File(dir, name)
                    if (dest.exists()) continue
                    try {
                        context.assets.open("seed/$name").use { input ->
                            dest.outputStream().use { input.copyTo(it) }
                        }
                    } catch (_: Exception) {
                    }
                }
                val llm = DurableStore.loadLlmJson(context)
                Python.getInstance().getModule("bridge").callAttr("init", dir.absolutePath, llm)
                started = true
            } finally {
                ready.countDown()
            }
        }
    }

    fun reloadLlm(context: Context) {
        awaitReady()
        val llm = DurableStore.loadLlmJson(context)
        val dir = File(context.filesDir, "lottery-data")
        synchronized(lock) {
            Python.getInstance().getModule("bridge").callAttr("init", dir.absolutePath, llm)
        }
    }

    fun dispatch(method: String, path: String, body: String?): String {
        awaitReady()
        val text = synchronized(lock) {
            Python.getInstance()
                .getModule("bridge")
                .callAttr("dispatch", method, path, body ?: "")
                .toString()
        }
        if (method.equals("POST", ignoreCase = true) && path.startsWith("/api/ops/llm")) {
            persistLlm()
        }
        return text
    }

    fun exportLlmJson(): String {
        awaitReady()
        return synchronized(lock) {
            Python.getInstance().getModule("bridge").callAttr("export_llm").toString()
        }
    }

    fun restoreLlm(json: String) {
        awaitReady()
        synchronized(lock) {
            Python.getInstance().getModule("bridge").callAttr("restore_llm", json)
        }
        persistLlm()
    }

    private fun persistLlm() {
        val context = app ?: return
        DurableStore.saveLlm(context, exportLlmJson())
    }

    private fun awaitReady() {
        if (started) return
        ready.await(20, TimeUnit.SECONDS)
        if (!started) throw IllegalStateException("本地引擎未就绪")
    }
}
