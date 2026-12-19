package vn.kozu.data.backup

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import vn.kozu.MainApplication
import vn.kozu.R
import vn.kozu.di.AppContainer
import vn.kozu.domain.model.AppSettings
import vn.kozu.util.AppStrings

val ScheduledBackupSections =
    setOf(
        BackupSection.SETTINGS,
        BackupSection.FAVORITES,
        BackupSection.PLAYLISTS,
        BackupSection.HISTORY,
    )

object BackupScheduler {
    private const val WORK_NAME = "kozu_scheduled_backup"

    fun apply(context: Context, settings: AppSettings) {
        val manager = WorkManager.getInstance(context)
        if (!settings.scheduledBackup || settings.backupDirectory.isBlank()) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }
        val interval = settings.backupSchedule.intervalDays(settings.backupCustomDays)
        val request =
            PeriodicWorkRequestBuilder<ScheduledBackupWorker>(interval, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build())
                .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    suspend fun runNow(context: Context, container: AppContainer): Result<Uri> = runCatching {
        writeToDirectory(context, container, container.settings.settings.first())
    }

    suspend fun writeToDirectory(
        context: Context,
        container: AppContainer,
        settings: AppSettings,
    ): Uri =
        withContext(Dispatchers.IO) {
            if (settings.backupDirectory.isBlank()) {
                throw BackupException(AppStrings.get(R.string.backup_directory_hint))
            }
            val resolver = context.contentResolver
            val tree = Uri.parse(settings.backupDirectory)
            val parent =
                DocumentsContract.buildDocumentUriUsingTree(
                    tree,
                    DocumentsContract.getTreeDocumentId(tree),
                )
            val temp = File(context.cacheDir, "kozu-scheduled-backup.zip")
            try {
                temp.outputStream().use { container.backup.create(ScheduledBackupSections, it) }
                val name =
                    if (settings.backupOverwrite) {
                        "${DriveBackup.FILE_PREFIX}.zip"
                    } else {
                        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
                        "${DriveBackup.FILE_PREFIX}-$stamp.zip"
                    }
                if (settings.backupOverwrite) deleteExisting(context, tree, name)
                val target =
                    DocumentsContract.createDocument(resolver, parent, "application/zip", name)
                        ?: throw BackupException(AppStrings.get(R.string.backup_directory_hint))
                resolver.openOutputStream(target)?.use { output ->
                    temp.inputStream().use { it.copyTo(output) }
                } ?: throw BackupException(AppStrings.get(R.string.backup_directory_hint))
                container.settings.setLastScheduledBackup(System.currentTimeMillis())
                if (settings.driveAccount.isNotBlank())
                    uploadToDrive(context, container, settings, temp, name)
                target
            } finally {
                temp.delete()
            }
        }

    suspend fun uploadToDrive(
        context: Context,
        container: AppContainer,
        settings: AppSettings,
        file: File,
        name: String,
    ) {
        if (settings.driveWifiOnly && isMetered(context)) return
        val drive = DriveBackup(context, container.httpClient)
        val auth = drive.authorize() as? DriveAuth.Granted ?: return
        drive.upload(auth.token, file, name)
        container.settings.setLastDriveBackup(System.currentTimeMillis())
    }

    fun isMetered(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return true
        return !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun deleteExisting(context: Context, tree: Uri, name: String) {
        val resolver = context.contentResolver
        val children =
            DocumentsContract.buildChildDocumentsUriUsingTree(
                tree,
                DocumentsContract.getTreeDocumentId(tree),
            )
        resolver
            .query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                ),
                null,
                null,
                null,
            )
            ?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(1) == name) {
                        val document =
                            DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0))
                        val _ = runCatching { DocumentsContract.deleteDocument(resolver, document) }
                    }
                }
            }
    }
}

class ScheduledBackupWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as MainApplication).container
        val settings = container.settings.settings.first()
        if (!settings.scheduledBackup) return Result.success()
        return BackupScheduler.runNow(applicationContext, container)
            .fold(
                onSuccess = { Result.success() },
                onFailure = {
                    if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
                },
            )
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}
