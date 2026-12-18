package io.github.leonfox28.hyperosfcmguard.update

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import io.github.leonfox28.hyperosfcmguard.BuildConfig
import io.github.leonfox28.hyperosfcmguard.data.DownloadState
import io.github.leonfox28.hyperosfcmguard.data.ReleaseInfo
import io.github.leonfox28.hyperosfcmguard.data.UpdateCheckState
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

object GitHubUpdater {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun checkLatestRelease(
        repo: String,
        currentVersion: String = BuildConfig.VERSION_NAME,
    ): UpdateCheckState =
        withContext(Dispatchers.IO) {
            val cleanRepo = repo.trim().trim('/')
            if (!cleanRepo.contains('/') || cleanRepo.split('/').size != 2) {
                return@withContext UpdateCheckState.Error("仓库格式无效，请使用 owner/repo 格式")
            }
            val url = "https://api.github.com/repos/$cleanRepo/releases/latest"
            val request =
                Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "HyperOS-FCM-Guard/${BuildConfig.VERSION_NAME}")
                    .build()

            try {
                client.newCall(request).execute().use { response ->
                    when (response.code) {
                        404 ->
                            return@withContext UpdateCheckState.UpToDate(
                                currentVersion = currentVersion,
                                latestTag = null,
                            )
                        403 ->
                            return@withContext UpdateCheckState.Error(
                                "GitHub API 触发频率限制 (HTTP 403)，请稍后再试"
                            )
                    }
                    if (!response.isSuccessful) {
                        return@withContext UpdateCheckState.Error(
                            "检查更新失败：HTTP ${response.code}"
                        )
                    }
                    val bodyStr = response.body.string()
                    if (bodyStr.isBlank()) {
                        return@withContext UpdateCheckState.Error("GitHub 返回内容为空")
                    }
                    val json = JSONObject(bodyStr)
                    val tagName = json.optString("tag_name", "").trim()
                    if (tagName.isEmpty()) {
                        return@withContext UpdateCheckState.Error("Release 缺少 tag_name")
                    }

                    val assets = json.optJSONArray("assets")
                    var apkName: String? = null
                    var apkUrl: String? = null
                    var apkSize = 0L
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.getJSONObject(i)
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkName = name
                                apkUrl = asset.optString("browser_download_url", "")
                                apkSize = asset.optLong("size", 0L)
                                if (name.contains("release", ignoreCase = true)) break
                            }
                        }
                    }

                    val release =
                        ReleaseInfo(
                            tagName = tagName,
                            versionName = SemVerComparator.normalize(tagName),
                            title = json.optString("name", tagName).ifBlank { tagName },
                            body = json.optString("body", "").trim(),
                            htmlUrl =
                                json.optString(
                                    "html_url",
                                    "https://github.com/$cleanRepo/releases",
                                ),
                            publishedAt = json.optString("published_at", ""),
                            apkName = apkName,
                            apkDownloadUrl = apkUrl?.takeIf { it.isNotBlank() },
                            apkSizeBytes = apkSize,
                        )

                    if (SemVerComparator.isNewer(tagName, currentVersion)) {
                        UpdateCheckState.UpdateAvailable(release)
                    } else {
                        UpdateCheckState.UpToDate(
                            currentVersion = currentVersion,
                            latestTag = tagName,
                        )
                    }
                }
            } catch (t: Throwable) {
                UpdateCheckState.Error("网络请求失败：${t.message ?: t.javaClass.simpleName}")
            }
        }

    fun downloadReleaseApk(context: Context, release: ReleaseInfo): Flow<DownloadState> =
        flow {
            val downloadUrl = release.apkDownloadUrl
            if (downloadUrl.isNullOrBlank()) {
                emit(DownloadState.Error("该 Release 未附带可下载的 APK 文件"))
                return@flow
            }
            val safeFileName =
                (release.apkName ?: "hyperos-fcm-guard-${release.tagName}.apk")
                    .replace(Regex("[^A-Za-z0-9._-]"), "_")

            emit(DownloadState.Downloading(safeFileName, 0L, release.apkSizeBytes))

            val downloadDir =
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: File(context.cacheDir, "updates").apply { mkdirs() }
            if (!downloadDir.exists()) downloadDir.mkdirs()

            val targetFile = File(downloadDir, safeFileName)
            val partFile = File(downloadDir, "$safeFileName.part")
            if (partFile.exists()) partFile.delete()

            val request =
                Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "HyperOS-FCM-Guard/${BuildConfig.VERSION_NAME}")
                    .build()

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        emit(DownloadState.Error("下载失败：HTTP ${response.code}"))
                        return@flow
                    }
                    val body = response.body
                    val total =
                        body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                    var bytesRead = 0L
                    var lastEmitTime = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count == -1) break
                                output.write(buffer, 0, count)
                                bytesRead += count
                                val now = System.currentTimeMillis()
                                if (now - lastEmitTime >= 120L || (total > 0 && bytesRead >= total)) {
                                    lastEmitTime = now
                                    emit(DownloadState.Downloading(safeFileName, bytesRead, total))
                                }
                            }
                            output.flush()
                        }
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }

                    val publicPath = exportToPublicDownloads(context, targetFile, safeFileName)
                    emit(DownloadState.Completed(targetFile, safeFileName, publicPath))
                }
            } catch (t: Throwable) {
                runCatching { partFile.delete() }
                if (t is kotlinx.coroutines.CancellationException) throw t
                emit(DownloadState.Error("下载中断：${t.message ?: t.javaClass.simpleName}"))
            }
        }
            .flowOn(Dispatchers.IO)

    private fun exportToPublicDownloads(
        context: Context,
        sourceFile: File,
        fileName: String,
    ): String? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/HyperOS-FCM-Guard"
                val values =
                    ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(
                            MediaStore.Downloads.MIME_TYPE,
                            "application/vnd.android.package-archive",
                        )
                        put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                val resolver = context.contentResolver
                val uri =
                    resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: return@runCatching null
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "/sdcard/$relativePath/$fileName"
            } else {
                sourceFile.absolutePath
            }
        }
            .getOrNull()
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> =
        runCatching {
            val uri: Uri =
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile,
                )
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            context.startActivity(intent)
        }

    fun openReleaseInBrowser(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
