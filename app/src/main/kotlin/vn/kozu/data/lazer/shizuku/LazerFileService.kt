package vn.kozu.data.lazer.shizuku

import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File
import kotlin.system.exitProcess
import vn.kozu.data.lazer.ILazerFileService

class LazerFileService : ILazerFileService.Stub() {
    override fun destroy() {
        Log.i(TAG, "Shizuku UserService destroy requested")
        exitProcess(0)
    }

    override fun findRoot(userId: Int): String {
        Log.i(TAG, "findRoot userId=$userId serviceUid=${android.os.Process.myUid()}")
        for (candidate in candidates(userId)) {
            val database = File(candidate, DATABASE_NAME)
            if (database.isFile && database.canRead()) {
                Log.i(TAG, "Found readable client.realm bytes=${database.length()}")
                return candidate
            }
        }
        Log.w(TAG, "No readable client.realm found for Android user $userId")
        return ""
    }

    override fun openFile(path: String?): ParcelFileDescriptor? {
        if (path.isNullOrBlank()) return null
        return try {
            val file = File(path).canonicalFile
            if (!isAllowed(file) || !file.isFile || !file.canRead()) {
                Log.w(TAG, "Denied or missing file request name=${file.name}")
                null
            } else {
                Log.d(TAG, "Opening read-only file name=${file.name} bytes=${file.length()}")
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
        } catch (error: Exception) {
            Log.e(TAG, "Could not open requested file", error)
            null
        }
    }

    private fun isAllowed(file: File): Boolean {
        val path = file.path
        return path.contains("/$LAZER_PACKAGE/") &&
            (path.startsWith("/storage/") ||
                path.startsWith("/sdcard/") ||
                path.startsWith("/data/") ||
                path.startsWith("/mnt/"))
    }

    private fun candidates(userId: Int): List<String> =
        listOf(
            "/storage/emulated/$userId/Android/data/$LAZER_PACKAGE/files",
            "/data/media/$userId/Android/data/$LAZER_PACKAGE/files",
            "/data/user/$userId/$LAZER_PACKAGE/files",
            "/data/data/$LAZER_PACKAGE/files",
        )

    private companion object {
        const val TAG = "KozuShizukuService"
        const val DATABASE_NAME = "client.realm"
        const val LAZER_PACKAGE = "sh.ppy.osulazer"
    }
}
