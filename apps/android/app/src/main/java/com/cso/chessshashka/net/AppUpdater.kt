package com.cso.chessshashka.net

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.cso.chessshashka.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String,
    val forceUpdate: Boolean,
    val sizeBytes: Long,
    val sha256: String?,
    val available: Boolean
)

object AppUpdater {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdate(baseUrl: String): AppReleaseInfo? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$baseUrl/api/app/version").build()
        runCatching {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val obj = JSONObject(resp.body?.string().orEmpty())
                val available = obj.optBoolean("available", false)
                val versionCode = obj.optInt("versionCode", BuildConfig.VERSION_CODE)
                if (!available || versionCode <= BuildConfig.VERSION_CODE) return@withContext null
                AppReleaseInfo(
                    versionCode = versionCode,
                    versionName = obj.optString("versionName", "1.0.0"),
                    apkUrl = obj.optString("apkUrl", "$baseUrl/download/chess-shashka.apk"),
                    releaseNotes = obj.optString("releaseNotes", ""),
                    forceUpdate = obj.optBoolean("forceUpdate", false),
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    sha256 = obj.optString("sha256", "").takeIf { it.isNotBlank() },
                    available = available
                )
            }
        }.getOrNull()
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "chess-shashka-${release.versionName}.apk")
            val tmpFile = File(dir, "chess-shashka-${release.versionName}.apk.part")

            val req = Request.Builder().url(release.apkUrl).build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                val body = resp.body ?: error("Empty response body")
                val total = body.contentLength().takeIf { it > 0 } ?: release.sizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            copied += read
                            if (total > 0) {
                                withContext(Dispatchers.Main) {
                                    onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
                val computedSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!release.sha256.isNullOrBlank() && !computedSha.equals(release.sha256, ignoreCase = true)) {
                    tmpFile.delete()
                    error("APK integrity check failed")
                }
                if (outFile.exists()) outFile.delete()
                if (!tmpFile.renameTo(outFile)) error("Failed to finalize APK file")
                outFile
            }
        }
    }

    fun launchInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
