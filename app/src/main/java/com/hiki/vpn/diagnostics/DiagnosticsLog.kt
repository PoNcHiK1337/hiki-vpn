package com.hiki.vpn.diagnostics

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Локальный диагностический журнал приложения.
 *
 * Пишет этапы подключения и ошибки в files/diagnostics/connection.log.
 * При ошибке подключения и при наличии сохранённого отчёта libbox о нативном
 * сбое публикует обезличенную копию в Downloads (HIKI-VPN-diagnostics.txt /
 * HIKI-VPN-native-crash.txt), чтобы пользователь мог передать её разработчику.
 * Секреты (VLESS-ссылки, UUID, ключи) вырезаются DiagnosticsRedactor.
 */
object DiagnosticsLog {

    private const val PREFS = "hiki_diagnostics"
    private const val KEY_LAST_CRASH = "last_imported_crash_key"
    private const val KEY_EXPORT_URI_PREFIX = "export_uri_"

    private const val LOG_DIR = "diagnostics"
    private const val LOG_FILE = "connection.log"
    private const val CRASH_COPY_FILE = "libbox-crash-report.txt"
    private const val DIAGNOSTICS_EXPORT_NAME = "HIKI-VPN-diagnostics.txt"
    private const val CRASH_EXPORT_NAME = "HIKI-VPN-native-crash.txt"

    private const val MAX_LOG_BYTES = 256 * 1024L
    private const val MAX_LOG_ENTRY_MESSAGE = 4000
    private const val MAX_LOG_ENTRY_STACK = 16_000
    private const val MAX_CRASH_REPORT_CHARS = 512 * 1024

    private val lock = Any()

    @Volatile
    private var ready = false
    private lateinit var appContext: Context

    fun initialize(context: Context) {
        synchronized(lock) {
            if (ready) return
            appContext = context.applicationContext
            runCatching { logDir().mkdirs() }
            ready = true
        }
    }

    fun info(tag: String, message: String) {
        append(Log.INFO, tag, message, null)
    }

    fun warn(tag: String, message: String, error: Throwable? = null) {
        append(Log.WARN, tag, message, error)
    }

    fun error(tag: String, message: String, error: Throwable? = null) {
        append(Log.ERROR, tag, message, error)
    }

    /**
     * Находит последний сохранённый libbox CrashReport (текущий или архивный),
     * копирует его в локальный журнал и публикует обезличенную копию в Downloads.
     * Повторно один и тот же файл не импортируется.
     */
    fun importPreviousNativeCrash() {
        if (!ready) return
        val context = appContext
        val crash = runCatching {
            NativeCrashImporter.findLatestCrashReport(context.filesDir)
        }.getOrNull() ?: return

        val key = "${crash.file.absolutePath}:${crash.size}:${crash.modifiedAt}"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_LAST_CRASH, null) == key) return

        val raw = runCatching {
            crash.file.readText().take(MAX_CRASH_REPORT_CHARS)
        }.getOrNull() ?: return

        val content = buildString {
            appendLine("HIKI VPN — локальный отчёт libbox о нативном сбое")
            appendLine("Импортировано: ${timestamp()}")
            appendLine()
            append(DiagnosticsRedactor.sanitize(raw))
        }

        runCatching { File(logDir(), CRASH_COPY_FILE).writeText(content) }
        publishToDownloads(CRASH_EXPORT_NAME, content)
        prefs.edit().putString(KEY_LAST_CRASH, key).apply()
        info(TAG, "Импортирован сохранённый отчёт libbox о нативном сбое (${raw.length} символов)")
    }

    /** Публикует текущий локальный журнал в Downloads для передачи разработчику. */
    fun publishDiagnostics() {
        if (!ready) return
        val content = runCatching {
            val source = File(logDir(), LOG_FILE)
            if (source.isFile) DiagnosticsRedactor.sanitize(source.readText()) else ""
        }.getOrDefault("")
        if (content.isBlank()) return
        publishToDownloads(DIAGNOSTICS_EXPORT_NAME, content)
    }

    private fun append(priority: Int, tag: String, message: String, error: Throwable?) {
        val safeMessage = DiagnosticsRedactor.sanitize(message).take(MAX_LOG_ENTRY_MESSAGE)
        runCatching { Log.println(priority, tag, safeMessage) }
        if (!ready) return

        val entry = buildString {
            append(timestamp())
            append(' ')
            append(levelLetter(priority))
            append('/')
            append(tag)
            append(": ")
            append(safeMessage)
            if (error != null) {
                append('\n')
                append(
                    DiagnosticsRedactor.sanitize(error.stackTraceToString())
                        .take(MAX_LOG_ENTRY_STACK),
                )
            }
            append('\n')
        }

        synchronized(lock) {
            runCatching {
                val file = File(logDir(), LOG_FILE)
                file.appendText(entry)
                rotateIfNeeded(file)
            }.onFailure {
                runCatching { Log.w(TAG, "diagnostics log write failed: ${it.javaClass.simpleName}") }
            }
        }
    }

    private fun rotateIfNeeded(file: File) {
        if (file.length() <= MAX_LOG_BYTES) return
        val content = file.readText()
        val tail = content.takeLast((MAX_LOG_BYTES / 2).toInt())
        val start = tail.indexOf('\n').let { if (it >= 0) it + 1 else 0 }
        file.writeText("[diagnostics] log truncated\n${tail.substring(start)}")
    }

    private fun publishToDownloads(name: String, content: String) {
        val context = appContext
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                publishToDownloadsApi29(context, name, content)
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return@runCatching
                dir.mkdirs()
                File(dir, name).writeText(content)
            }
        }.onFailure {
            runCatching { Log.w(TAG, "diagnostics export failed: ${it.javaClass.simpleName}") }
        }
    }

    private fun publishToDownloadsApi29(context: Context, name: String, content: String) {
        val resolver = context.contentResolver
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val uriKey = KEY_EXPORT_URI_PREFIX + name
        val bytes = content.toByteArray(Charsets.UTF_8)

        val savedUri = prefs.getString(uriKey, null)?.let(Uri::parse)
        if (savedUri != null) {
            val pending = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val updated = resolver.update(savedUri, pending, null, null)
            if (updated > 0) {
                resolver.openOutputStream(savedUri, "wt")?.use { it.write(bytes) }
                val done = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(savedUri, done, null, null)
                return
            }
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
        val done = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }
        resolver.update(uri, done, null, null)
        prefs.edit().putString(uriKey, uri.toString()).apply()
    }

    private fun logDir(): File = File(appContext.filesDir, LOG_DIR)

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())

    private fun levelLetter(priority: Int): String = when (priority) {
        Log.ERROR -> "E"
        Log.WARN -> "W"
        Log.INFO -> "I"
        Log.DEBUG -> "D"
        else -> "V"
    }

    private const val TAG = "HikiDiagnostics"
}
