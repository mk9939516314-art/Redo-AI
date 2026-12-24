package ai.antigem.data.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import ai.antigem.BuildConfig
import ai.antigem.data.local.StorageSpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File

private const val TAG = "RedoAiUpdater"
// Redo AI's OWN update source — completely isolated from upstream AntiGem.
private const val REDO_REPO = "mk9939516314-art/Redo-AI"
private const val DEFAULT_VERSION_URL = "https://raw.githubusercontent.com/$REDO_REPO/main/version.json"
private const val UPDATE_PREFS = "redo_ai_update_prefs"
private const val KEY_SKIPPED_CODE = "skipped_version_code"

/** Kept for call-site compatibility with existing Settings screens. */
object BetaUpdates {
    fun isEnabled(context: Context): Boolean = false
    fun setEnabled(context: Context, enabled: Boolean) = Unit
    fun turnedOffByStable(context: Context): Boolean = false
    fun offNoticeDue(context: Context): Boolean = false
    fun offNoticeShown(context: Context) = Unit
}

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val currentVersionCode: Int,
    val currentVersionName: String,
    val downloadUrl: String,
    val changelog: List<String>,
    val isCritical: Boolean = false
)

sealed class DownloadState {
    object Idle : DownloadState()
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedText: String = "",
        val etaText: String = "",
        val streams: Int = 1
    ) : DownloadState()
    data class Completed(val file: File) : DownloadState()
    data class Error(val message: String) : DownloadState()
}

class AppUpdateManager(private val context: Context) {

    private val httpClient = FastDownloader.client
    private val prefs = context.getSharedPreferences(UPDATE_PREFS, Context.MODE_PRIVATE)

    fun skipVersion(versionCode: Int) {
        prefs.edit().putInt(KEY_SKIPPED_CODE, versionCode).apply()
    }

    fun isVersionSkipped(versionCode: Int): Boolean =
        prefs.getInt(KEY_SKIPPED_CODE, -1) == versionCode

    /**
     * Checks Redo AI's own version.json on GitHub (`mk9939516314-art/Redo-AI`).
     * Supports both Force updates (`is_critical: true` or `current < min_supported_version_code`)
     * and Optional updates (`is_critical: false`, dismissible/skippable by the user).
     */
    suspend fun checkForUpdates(
        versionJsonUrl: String = DEFAULT_VERSION_URL,
        forceCheck: Boolean = false
    ): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        if (BuildConfig.DEBUG && !forceCheck) return@withContext Result.success(null)
        try {
            val request = Request.Builder()
                .url("$versionJsonUrl?t=${System.currentTimeMillis()}")
                .header("User-Agent", "RedoAI-Updater/${BuildConfig.VERSION_NAME}")
                .header("Cache-Control", "no-cache")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errorMsg = when (response.code) {
                        404 -> "Update manifest not found on Redo AI repository."
                        403 -> "GitHub rate limit reached. Please try again shortly."
                        else -> "Update check failed: HTTP ${response.code}"
                    }
                    return@withContext Result.failure(Exception(errorMsg))
                }

                val rawJson = response.body?.string().orEmpty()
                if (rawJson.isBlank()) return@withContext Result.failure(Exception("Empty update manifest"))

                val json = JSONObject(rawJson)
                val remoteCode = json.optInt("version_code", 0)
                val remoteName = json.optString("version_name", "")
                val minSupported = json.optInt("min_supported_version_code", 0)
                val isCritical = json.optBoolean("is_critical", false) || BuildConfig.VERSION_CODE < minSupported
                val customApkUrl = json.optString("apk_url", "").trim()
                val downloadUrl = if (customApkUrl.isNotBlank()) customApkUrl else apkUrl(remoteName)

                if (remoteCode <= BuildConfig.VERSION_CODE || remoteName.isBlank()) {
                    return@withContext Result.success(null)
                }
                if (!forceCheck && !isCritical && isVersionSkipped(remoteCode)) {
                    return@withContext Result.success(null)
                }
                if (!isPublished(downloadUrl)) {
                    return@withContext Result.success(null)
                }

                val changelog = changelogOf(json)
                Result.success(
                    AppUpdateInfo(
                        versionCode = remoteCode,
                        versionName = remoteName,
                        currentVersionCode = BuildConfig.VERSION_CODE,
                        currentVersionName = BuildConfig.VERSION_NAME,
                        downloadUrl = downloadUrl,
                        changelog = changelog,
                        isCritical = isCritical
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Update check failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun changelogOf(json: JSONObject): List<String> = when (val raw = json.opt("changelog")) {
        is org.json.JSONArray -> (0 until raw.length()).mapNotNull { jsonLine ->
            raw.optString(jsonLine).takeIf { it.isNotBlank() }
        }
        is String -> if (raw.isNotBlank()) listOf(raw) else listOf("Performance improvements and bug fixes.")
        else -> listOf("Performance improvements and bug fixes.")
    }

    private fun apkUrl(versionName: String) =
        "https://github.com/$REDO_REPO/releases/download/v$versionName/RedoAI-v$versionName-arm64.apk"

    private fun isPublished(url: String): Boolean = try {
        val probe = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", "RedoAI-Updater/${BuildConfig.VERSION_NAME}")
            .build()
        httpClient.newCall(probe).execute().use { it.isSuccessful || it.isRedirect }
    } catch (_: Exception) {
        false
    }

    suspend fun findChrootBuild(versionJsonUrl: String = DEFAULT_VERSION_URL): Result<String> =
        Result.failure(Exception("Chroot builds are not used in Redo AI."))

    /**
     * High-speed 8-stream parallel APK download with real-time MB/s speed and ETA.
     */
    suspend fun downloadApkFast(
        downloadUrl: String,
        onProgress: (FastDownloader.Progress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        var targetFile: File? = null
        try {
            val targetDir = context.cacheDir
            // Remove older cached update APKs first to keep storage clean
            targetDir.listFiles { f -> f.name.startsWith("redoAI_update_") }?.forEach { it.delete() }

            val apkFile = File(targetDir, "redoAI_update_${System.currentTimeMillis()}.apk")
            targetFile = apkFile

            val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
            val size = FastDownloader.download(
                url = downloadUrl,
                destination = apkFile,
                userAgent = "RedoAI-Updater/${BuildConfig.VERSION_NAME}",
                parallelConnections = 8,
                onProgress = { progress ->
                    mainHandler.post { onProgress(progress) }
                }
            )
            if (size < 1024L * 1024L) {
                apkFile.delete()
                return@withContext Result.failure(Exception("Downloaded APK appears incomplete."))
            }
            Result.success(apkFile)
        } catch (e: Exception) {
            Log.e(TAG, "Fast APK download error: ${e.message}", e)
            targetFile?.delete()
            if (StorageSpace.isOutOfSpace(e)) {
                return@withContext Result.failure(Exception(StorageSpace.outOfSpaceMessage("the update")))
            }
            Result.failure(e)
        }
    }

    suspend fun downloadApk(
        downloadUrl: String,
        onProgress: (Float, Long, Long) -> Unit
    ): Result<File> = downloadApkFast(downloadUrl) { p ->
        onProgress(p.fraction, p.bytesDownloaded, p.totalBytes)
    }

    /** Launches Android's system Package Installer via FileProvider. */
    fun installApk(apkFile: File): Boolean {
        return try {
            val authority = "${context.packageName}.fileprovider"
            val apkUri = FileProvider.getUriForFile(context, authority, apkFile)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    val manageIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(manageIntent)
                    return false
                }
            }

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch package installer: ${e.message}", e)
            false
        }
    }

    companion object {
        const val REPO_URL = "https://github.com/$REDO_REPO"
        const val RELEASES_URL = "https://github.com/$REDO_REPO/releases"
        const val ISSUES_URL = "https://github.com/$REDO_REPO/issues/new"
    }
}
