package vn.kozu.data.backup

import com.google.android.gms.auth.GoogleAuthUtil
import okhttp3.FormBody
import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import vn.kozu.R
import vn.kozu.util.AppStrings

data class DriveBackupFile(
    val id: String,
    val name: String,
    val modifiedAt: Long,
    val sizeBytes: Long,
)

sealed interface DriveAuth {
    data class Granted(val token: String, val email: String?) : DriveAuth

    data class NeedsConsent(val intent: PendingIntent) : DriveAuth

    data class Failed(val message: String) : DriveAuth
}

class DriveBackup(context: Context, private val client: OkHttpClient) {
    private val appContext = context.applicationContext

    suspend fun authorize(account: String? = null): DriveAuth {
        val request =
            AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(SCOPE_FILE)))
                .apply {
                    if (account != null && '@' in account) {
                        setAccount(Account(account, ACCOUNT_TYPE))
                    }
                }
                .build()
        val outcome =
            suspendCancellableCoroutine<DriveAuth> { continuation ->
                Identity.getAuthorizationClient(appContext)
                    .authorize(request)
                    .addOnSuccessListener { result ->
                        val pending = result.pendingIntent
                        val outcome =
                            if (result.hasResolution() && pending != null) {
                                DriveAuth.NeedsConsent(pending)
                            } else {
                                granted(result, account)
                            }
                        if (continuation.isActive) continuation.resume(outcome)
                    }
                    .addOnFailureListener { error ->
                        val message = describe(error)
                        if (continuation.isActive) continuation.resume(DriveAuth.Failed(message))
                    }
            }
        return withEmail(outcome)
    }

    suspend fun complete(data: Intent?, account: String?): DriveAuth =
        try {
            val result =
                Identity.getAuthorizationClient(appContext).getAuthorizationResultFromIntent(data)
            withEmail(granted(result, account))
        } catch (e: ApiException) {
            DriveAuth.Failed(describe(e))
        }

    private fun granted(result: AuthorizationResult, account: String?): DriveAuth {
        val token = result.accessToken
        return if (token.isNullOrBlank() || SCOPE_FILE !in result.grantedScopes) {
            DriveAuth.Failed(AppStrings.get(R.string.drive_auth_failed))
        } else {
            DriveAuth.Granted(token, account?.takeIf { '@' in it })
        }
    }

    private suspend fun withEmail(auth: DriveAuth): DriveAuth =
        if (auth is DriveAuth.Granted && auth.email == null) {
            auth.copy(email = accountEmail(auth.token))
        } else {
            auth
        }

    fun signingSha1(): String = runCatching {
        val info =
            appContext.packageManager.getPackageInfo(
                appContext.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES,
            )
        val certificate = info.signingInfo!!.apkContentsSigners.first().toByteArray()
        MessageDigest.getInstance("SHA-1").digest(certificate).joinToString(":") {
            "%02X".format(it)
        }
    }
        .getOrDefault("")

    private fun describe(error: Throwable): String {
        val code = (error as? ApiException)?.statusCode
        val unregistered =
            code == CommonStatusCodes.DEVELOPER_ERROR ||
                error.message.orEmpty().contains("UNREGISTERED_ON_API_CONSOLE")
        return when {
            unregistered ->
                AppStrings.get(
                    R.string.drive_setup_required,
                    appContext.packageName,
                    signingSha1(),
                )
            code == CommonStatusCodes.CANCELED -> AppStrings.get(R.string.drive_auth_cancelled)
            else -> error.message ?: AppStrings.get(R.string.drive_auth_failed)
        }
    }

    private suspend fun accountEmail(token: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val body =
                    execute(
                        Request.Builder()
                            .url("$ABOUT_URL?fields=user(emailAddress)")
                            .header("Authorization", "Bearer $token")
                            .build(),
                    )
                JSONObject(body).optJSONObject("user")?.optString("emailAddress")
            }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
        }

    suspend fun revoke(account: String) {
        val token = (authorize(account) as? DriveAuth.Granted)?.token ?: return
        withContext(Dispatchers.IO) {
            val _ = runCatching {
                execute(
                    Request.Builder()
                        .url(REVOKE_URL)
                        .post(FormBody.Builder().add("token", token).build())
                        .build(),
                )
            }
            val _ = runCatching { GoogleAuthUtil.clearToken(appContext, token) }
        }
    }

    private fun search(token: String, query: String, fields: String): JSONArray {
        val url =
            FILES_URL.toHttpUrl()
                .newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("orderBy", "modifiedTime desc")
                .addQueryParameter("pageSize", "20")
                .addQueryParameter("fields", "files($fields)")
                .build()
        val body =
            execute(Request.Builder().url(url).header("Authorization", "Bearer $token").build())
        return JSONObject(body).optJSONArray("files") ?: JSONArray()
    }

    private fun folderId(token: String): String {
        val query = "mimeType='$FOLDER_TYPE' and name='$FOLDER_NAME' and trashed=false"
        search(token, query, "id").optJSONObject(0)?.let { return it.getString("id") }
        val metadata = JSONObject().put("name", FOLDER_NAME).put("mimeType", FOLDER_TYPE)
        val body =
            execute(
                Request.Builder()
                    .url("$FILES_URL?fields=id")
                    .header("Authorization", "Bearer $token")
                    .post(metadata.toString().toRequestBody(JSON_TYPE.toMediaType()))
                    .build(),
            )
        return JSONObject(body).getString("id")
    }

    suspend fun latest(token: String): DriveBackupFile? = list(token).firstOrNull()

    suspend fun list(token: String): List<DriveBackupFile> =
        withContext(Dispatchers.IO) {
            val files =
                search(
                    token,
                    "name contains '$FILE_PREFIX' and trashed=false",
                    "id,name,modifiedTime,size",
                )
            (0 until files.length()).mapNotNull { index ->
                val item = files.optJSONObject(index) ?: return@mapNotNull null
                val name = item.optString("name")
                if (!name.startsWith(FILE_PREFIX)) return@mapNotNull null
                DriveBackupFile(
                    id = item.optString("id"),
                    name = name,
                    modifiedAt = parseTime(item.optString("modifiedTime")),
                    sizeBytes = item.optString("size").toLongOrNull() ?: 0L,
                )
            }
        }

    suspend fun upload(token: String, file: File, name: String) =
        withContext(Dispatchers.IO) {
            val metadata =
                JSONObject()
                    .put("name", name)
                    .put("parents", JSONArray().put(folderId(token)))
                    .toString()
            val multipart =
                MultipartBody.Builder()
                    .setType("multipart/related".toMediaType())
                    .addPart(metadata.toRequestBody(JSON_TYPE.toMediaType()))
                    .addPart(file.asRequestBody("application/zip".toMediaType()))
                    .build()
            execute(
                Request.Builder()
                    .url("$UPLOAD_URL?uploadType=multipart")
                    .header("Authorization", "Bearer $token")
                    .post(multipart)
                    .build(),
            )
            list(token).drop(KEEP_COUNT).forEach { old -> delete(token, old.id) }
        }

    suspend fun download(token: String, id: String, destination: File) =
        withContext(Dispatchers.IO) {
            val request =
                Request.Builder()
                    .url("$FILES_URL/$id?alt=media")
                    .header("Authorization", "Bearer $token")
                    .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException(httpMessage(response.code))
                destination.parentFile?.mkdirs()
                response.body.byteStream().use { input ->
                    destination.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }

    private fun delete(token: String, id: String) {
        val _ = runCatching {
            client
                .newCall(
                    Request.Builder()
                        .url("$FILES_URL/$id")
                        .header("Authorization", "Bearer $token")
                        .delete()
                        .build(),
                )
                .execute()
                .close()
        }
    }

    private fun execute(request: Request): String =
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException(httpMessage(response.code))
            response.body.string()
        }

    private fun httpMessage(code: Int): String = AppStrings.get(R.string.drive_http_error, code)

    private fun parseTime(value: String): Long = runCatching {
        java.time.Instant.parse(value).toEpochMilli()
    }
        .getOrDefault(0L)

    companion object {
        const val FILE_PREFIX = "kozu-backup"
        private const val REVOKE_URL = "https://oauth2.googleapis.com/revoke"
        private const val FOLDER_NAME = "Kozu"
        private const val FOLDER_TYPE = "application/vnd.google-apps.folder"
        private const val JSON_TYPE = "application/json; charset=UTF-8"
        private const val ACCOUNT_TYPE = "com.google"
        private const val SCOPE_FILE = "https://www.googleapis.com/auth/drive.file"
        private const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val ABOUT_URL = "https://www.googleapis.com/drive/v3/about"
        private const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val KEEP_COUNT = 5
    }
}