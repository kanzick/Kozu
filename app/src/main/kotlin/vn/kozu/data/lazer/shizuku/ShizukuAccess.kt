package vn.kozu.data.lazer.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.RemoteException
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.InputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import vn.kozu.data.lazer.ILazerFileService
import vn.kozu.data.lazer.LAZER_DATABASE_NAME
import vn.kozu.data.lazer.LazerAccessException
import vn.kozu.data.lazer.LazerAccessProblem
import vn.kozu.data.lazer.LazerDataSource
import vn.kozu.data.lazer.copyStreamTo
import vn.kozu.data.lazer.lazerFilePath

class ShizukuConnection
internal constructor(
    val service: ILazerFileService,
    private val args: Shizuku.UserServiceArgs,
    private val connection: ServiceConnection,
) {
    fun release() {
        try {
            Shizuku.unbindUserService(args, connection, true)
        } catch (error: Throwable) {
            Log.w(TAG, "Failed to release Shizuku UserService", error)
        }
    }

    private companion object {
        const val TAG = "KozuShizuku"
    }
}

enum class ShizukuState {
    MISSING,
    STOPPED,
    UNSUPPORTED,
    NEEDS_PERMISSION,
    READY,
}

object ShizukuAccess {
    const val MANAGER_PACKAGE = "moe.shizuku.privileged.api"
    const val DOWNLOAD_URL = "https://shizuku.rikka.app/download/"
    private const val TAG = "KozuShizuku"
    private const val API_PERMISSION = "moe.shizuku.manager.permission.API_V23"
    private const val REQUEST_CODE = 4217
    private const val SERVICE_TIMEOUT_MS = 12_000L
    private const val ROOT_TIMEOUT_MS = 8_000L
    private const val PERMISSION_TIMEOUT_MS = 30_000L

    fun isInstalled(context: Context): Boolean =
        try {
            packageInfo(context, MANAGER_PACKAGE)
            true
        } catch (_: Exception) {
            false
        }

    @Suppress("DEPRECATION")
    private fun packageInfo(
        context: Context,
        packageName: String,
        flags: Int = 0,
    ) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(flags.toLong()),
            )
        } else {
            context.packageManager.getPackageInfo(packageName, flags)
        }

    fun isRunning(): Boolean =
        try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }

    private fun isSupported(): Boolean =
        try {
            !Shizuku.isPreV11()
        } catch (_: Throwable) {
            false
        }

    private fun hasRemotePermission(): Boolean =
        try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (error: Throwable) {
            Log.w(TAG, "Shizuku permission check failed", error)
            false
        }

    fun hasPermission(context: Context): Boolean =
        declaresApiPermission(context) && isRunning() && isSupported() && hasRemotePermission()

    private fun declaresApiPermission(context: Context): Boolean =
        try {
            packageInfo(context, context.packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions
                ?.contains(API_PERMISSION) == true
        } catch (error: Exception) {
            Log.w(TAG, "Could not inspect merged manifest permissions", error)
            false
        }

    fun state(context: Context): ShizukuState {
        val running = isRunning()
        val declared = declaresApiPermission(context)
        val supported = running && isSupported()
        val granted = supported && declared && hasRemotePermission()
        val current =
            when {
                !running -> if (isInstalled(context)) ShizukuState.STOPPED else ShizukuState.MISSING
                !supported -> ShizukuState.UNSUPPORTED
                !declared || !granted -> ShizukuState.NEEDS_PERMISSION
                else -> ShizukuState.READY
            }
        Log.d(
            TAG,
            "state=$current binder=$running apiDeclared=$declared supported=$supported permission=$granted",
        )
        return current
    }

    suspend fun requestPermission(context: Context): Boolean =
        withContext(Dispatchers.Main.immediate) {
            if (!isRunning() || !isSupported()) {
                Log.e(
                    TAG,
                    "Cannot request access: Shizuku binder is not running or API is unsupported",
                )
                return@withContext false
            }
            if (!declaresApiPermission(context)) {
                Log.e(
                    TAG,
                    "Cannot request access: merged manifest does not declare $API_PERMISSION",
                )
                return@withContext false
            }
            if (hasPermission(context)) return@withContext true

            val grantResult =
                try {
                    withTimeout(PERMISSION_TIMEOUT_MS) {
                        suspendCancellableCoroutine { continuation ->
                            val listener =
                                object : Shizuku.OnRequestPermissionResultListener {
                                    override fun onRequestPermissionResult(
                                        requestCode: Int,
                                        grantResult: Int,
                                    ) {
                                        if (requestCode != REQUEST_CODE) return
                                        Shizuku.removeRequestPermissionResultListener(this)
                                        Log.i(TAG, "permission callback result=$grantResult")
                                        if (continuation.isActive) {
                                            continuation.resume(
                                                grantResult == PackageManager.PERMISSION_GRANTED,
                                            )
                                        }
                                    }
                                }
                            Shizuku.addRequestPermissionResultListener(listener)
                            continuation.invokeOnCancellation {
                                Shizuku.removeRequestPermissionResultListener(listener)
                            }
                            try {
                                Shizuku.requestPermission(REQUEST_CODE)
                            } catch (error: Throwable) {
                                Shizuku.removeRequestPermissionResultListener(listener)
                                Log.e(TAG, "Shizuku.requestPermission failed", error)
                                if (continuation.isActive) continuation.resume(false)
                            }
                        }
                    }
                } catch (error: TimeoutCancellationException) {
                    Log.e(TAG, "Timed out waiting for Shizuku permission result", error)
                    false
                }

            val confirmed = grantResult && hasPermission(context)
            val remoteUid = if (confirmed) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
            Log.i(TAG, "permission confirmed=$confirmed remoteUid=$remoteUid")
            confirmed
        }

    private suspend fun connect(context: Context): ShizukuConnection =
        withContext(Dispatchers.Main.immediate) {
            if (!isRunning() || !hasPermission(context)) {
                throw LazerAccessException(
                    LazerAccessProblem.SHIZUKU_DENIED,
                    "Shizuku permission is not available when connecting to the file service",
                )
            }

            val appContext = context.applicationContext
            val appPackageInfo = packageInfo(appContext, appContext.packageName)
            val versionCode = PackageInfoCompat.getLongVersionCode(appPackageInfo).toInt()
            val args =
                Shizuku.UserServiceArgs(
                        ComponentName(appContext.packageName, LazerFileService::class.java.name),
                    )
                    .processNameSuffix("lazer")
                    .daemon(false)
                    .tag("kozu-lazer-files")
                    .version(versionCode)

            withTimeout(SERVICE_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val connection =
                        object : ServiceConnection {
                            private fun fail(error: Throwable) {
                                try {
                                    Shizuku.unbindUserService(args, this, true)
                                } catch (unbindError: Throwable) {
                                    Log.w(TAG, "Could not unbind failed UserService", unbindError)
                                }
                                if (continuation.isActive) continuation.resumeWithException(error)
                            }

                            override fun onServiceConnected(
                                name: ComponentName?,
                                binder: IBinder?,
                            ) {
                                if (!continuation.isActive) return
                                try {
                                    val liveBinder =
                                        binder?.takeIf { it.pingBinder() }
                                            ?: throw IllegalStateException(
                                                "Shizuku returned an invalid UserService binder",
                                            )
                                    val service =
                                        ILazerFileService.Stub.asInterface(liveBinder)
                                            ?: throw IllegalStateException(
                                                "Could not create the Kozu file-service interface",
                                            )
                                    Log.i(TAG, "UserService connected component=$name")
                                    if (continuation.isActive) {
                                        continuation.resume(ShizukuConnection(service, args, this))
                                    } else {
                                        Shizuku.unbindUserService(args, this, true)
                                    }
                                } catch (error: Throwable) {
                                    fail(error)
                                }
                            }

                            override fun onServiceDisconnected(name: ComponentName?) {
                                Log.w(TAG, "UserService disconnected component=$name")
                                if (continuation.isActive) {
                                    fail(RemoteException("Shizuku UserService disconnected"))
                                }
                            }

                            override fun onBindingDied(name: ComponentName?) {
                                Log.e(TAG, "UserService binding died component=$name")
                                fail(RemoteException("Shizuku UserService binding died"))
                            }

                            override fun onNullBinding(name: ComponentName?) {
                                Log.e(TAG, "UserService returned a null binding component=$name")
                                fail(
                                    IllegalStateException(
                                        "Shizuku UserService returned a null binding",
                                    ),
                                )
                            }
                        }

                    continuation.invokeOnCancellation {
                        try {
                            Shizuku.unbindUserService(args, connection, true)
                        } catch (error: Throwable) {
                            Log.w(TAG, "Unbind after connection cancellation failed", error)
                        }
                    }
                    try {
                        Shizuku.bindUserService(args, connection)
                        Log.i(
                            TAG,
                            "bindUserService requested tag=kozu-lazer-files version=$versionCode",
                        )
                    } catch (error: Throwable) {
                        Log.e(TAG, "Shizuku.bindUserService failed", error)
                        try {
                            Shizuku.unbindUserService(args, connection, true)
                        } catch (unbindError: Throwable) {
                            Log.w(TAG, "Unbind after bindUserService failure failed", unbindError)
                        }
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                }
            }
        }

    private suspend fun openUserService(
        context: Context,
        userId: Int,
    ): LazerDataSource {
        val connection = connect(context)
        val root =
            try {
                withTimeout(ROOT_TIMEOUT_MS) {
                    withContext(Dispatchers.IO) { connection.service.findRoot(userId) }
                }
            } catch (error: Throwable) {
                connection.release()
                throw error
            }
        if (root.isNullOrBlank()) {
            connection.release()
            throw LazerAccessException(
                LazerAccessProblem.DATA_NOT_FOUND,
                "Shizuku could not find osu!lazer's files directory for Android user $userId",
            )
        }
        Log.i(TAG, "osu!lazer root found through Shizuku")
        return ShizukuLazerSource(connection, root)
    }

    suspend fun open(context: Context): LazerDataSource {
        when (state(context)) {
            ShizukuState.MISSING -> {
                throw LazerAccessException(LazerAccessProblem.SHIZUKU_MISSING)
            }

            ShizukuState.STOPPED -> {
                throw LazerAccessException(LazerAccessProblem.SHIZUKU_STOPPED)
            }

            ShizukuState.UNSUPPORTED -> {
                throw LazerAccessException(LazerAccessProblem.SHIZUKU_UNSUPPORTED)
            }

            ShizukuState.NEEDS_PERMISSION -> {
                if (!requestPermission(context) || !hasPermission(context)) {
                    throw LazerAccessException(
                        LazerAccessProblem.SHIZUKU_DENIED,
                        "Shizuku did not confirm Kozu's authorization. Check the permission in Shizuku and retry.",
                    )
                }
            }

            ShizukuState.READY -> {}
        }

        val remoteUid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
        val userId = Process.myUid() / 100_000
        Log.i(TAG, "opening osu!lazer source userId=$userId shizukuRemoteUid=$remoteUid")
        return try {
            openUserService(context.applicationContext, userId)
        } catch (error: TimeoutCancellationException) {
            throw LazerAccessException(
                LazerAccessProblem.SHIZUKU_SERVICE,
                "Timed out while connecting to Shizuku's file service",
                error,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: LazerAccessException) {
            throw error
        } catch (error: Throwable) {
            Log.e(TAG, "Unexpected Shizuku UserService failure", error)
            throw LazerAccessException(LazerAccessProblem.SHIZUKU_SERVICE, error.message, error)
        }
    }
}

class ShizukuLazerSource
internal constructor(
    private val connection: ShizukuConnection,
    private val root: String,
) : LazerDataSource {
    override suspend fun copyDatabase(
        target: File,
        onProgress: (Long) -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            Log.i("KozuShizuku", "Opening osu!lazer Realm through Shizuku UserService")
            val descriptor =
                try {
                    connection.service.openFile("$root/$LAZER_DATABASE_NAME")
                } catch (error: RemoteException) {
                    Log.e("KozuShizuku", "Remote openFile(client.realm) failed", error)
                    throw LazerAccessException(
                        LazerAccessProblem.SHIZUKU_SERVICE,
                        error.message,
                        error,
                    )
                } ?: throw LazerAccessException(LazerAccessProblem.DATA_NOT_FOUND)
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                copyStreamTo(input, target, onProgress)
            }
            Log.i("KozuShizuku", "client.realm copied bytes=${target.length()}")
        }
    }

    override suspend fun openFile(hash: String): InputStream? =
        withContext(Dispatchers.IO) {
            val relative = lazerFilePath(hash) ?: return@withContext null
            try {
                connection.service.openFile("$root/$relative")?.let {
                    ParcelFileDescriptor.AutoCloseInputStream(it)
                }
            } catch (error: RemoteException) {
                Log.w("KozuShizuku", "Remote openFile failed for a beatmap asset", error)
                null
            }
        }

    override fun close() = connection.release()
}
