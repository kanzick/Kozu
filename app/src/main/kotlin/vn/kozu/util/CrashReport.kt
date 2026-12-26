package vn.kozu.util

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File

object CrashReport {
    private const val FILE_NAME = "last_crash.txt"
    private const val PREFS = "crash_report"
    private const val KEY_SEEN = "seen_at"
    private const val MAX_CHARS = 16_000

    fun install(context: Context) {
        val file = File(context.filesDir, FILE_NAME)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val _ = runCatching {
                file.writeText("${thread.name}\n${error.stackTraceToString().take(MAX_CHARS)}")
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun consume(context: Context): String? =
        runCatching {
                val file = File(context.filesDir, FILE_NAME)
                val trace = if (file.isFile) file.readText() else null
                file.delete()
                listOfNotNull(exitReason(context), trace)
                    .joinToString("\n\n")
                    .ifBlank { null }
            }
            .getOrNull()

    private fun exitReason(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val manager = context.getSystemService(ActivityManager::class.java) ?: return null
        val exit =
            manager.getHistoricalProcessExitReasons(null, 0, 1).firstOrNull() ?: return null
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (exit.timestamp <= prefs.getLong(KEY_SEEN, 0L)) return null
        prefs.edit().putLong(KEY_SEEN, exit.timestamp).apply()
        val kind =
            when (exit.reason) {
                ApplicationExitInfo.REASON_ANR -> "ANR"
                ApplicationExitInfo.REASON_CRASH -> "CRASH"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "NATIVE CRASH"
                ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW MEMORY"
                else -> return null
            }
        return "$kind · ${Build.MODEL} · Android ${Build.VERSION.RELEASE}\n${exit.description.orEmpty()}"
    }
}
