package com.appstudio.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.net.SocketTimeoutException
import java.net.ConnectException

class ArtifactDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val id = inputData.getString("build_id") ?: return@withContext Result.failure()
        val artifact = inputData.getString("artifact") ?: return@withContext Result.failure()
        if (artifact != "apk" && artifact != "aab") return@withContext Result.failure()
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            BuildNotifications.show(applicationContext, "download-$id-$artifact", "Storage permission required", "Allow file access to save files in App Compiler.", false)
            return@withContext Result.failure()
        }
        if (Build.VERSION.SDK_INT in 23..29 && ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            BuildNotifications.show(applicationContext, "download-$id-$artifact", "Storage permission required", "Allow storage access to save files in App Compiler.", false)
            return@withContext Result.failure()
        }
        val folder = File(Environment.getExternalStorageDirectory(), "App Compiler")
        if (!folder.exists() && !folder.mkdirs()) {
            BuildNotifications.show(applicationContext, "download-$id-$artifact", "Download failed", "Could not create the App Compiler folder.", false)
            return@withContext Result.failure()
        }
        val output = File(folder, "APKCompiler-${id.take(8)}.$artifact")
        if (output.isFile && output.length() > 0L) return@withContext Result.success()
        val temp = File(folder, output.name + ".part")
        var connection: HttpURLConnection? = null
        val notificationId = (id.hashCode() xor artifact.hashCode()).let { if (it == Int.MIN_VALUE) 1 else kotlin.math.abs(it) }
        try {
            setForeground(createForegroundInfo(notificationId, "Preparing ${artifact.uppercase()} download", 0, true))
            val existingBytes = if (temp.isFile) temp.length() else 0L
            fun open(): HttpURLConnection {
                val token = Auth.validAccessToken() ?: throw IllegalStateException("Please sign in again to download.")
                return (URL(Api.downloadUrl(id, artifact)).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 30_000
                    readTimeout = 120_000
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("Authorization", "Bearer $token")
                    if (existingBytes > 0L) setRequestProperty("Range", "bytes=$existingBytes-")
                }
            }
            connection = open()
            var code = connection.responseCode
            if (code == 401 && Auth.refreshBlocking()) {
                connection.disconnect()
                connection = open()
                code = connection.responseCode
            }
            var append = existingBytes > 0L && code == HttpURLConnection.HTTP_PARTIAL
            if (existingBytes > 0L && code == HttpURLConnection.HTTP_OK) {
                temp.delete()
                append = false
            }
            if (code !in 200..299) throw IllegalStateException("Download request failed ($code).")
            val total = connection.contentLengthLong + if (append) existingBytes else 0L
            var downloaded = if (append) existingBytes else 0L
            connection.inputStream.use { input ->
                FileOutputStream(temp, append).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var count: Int
                    var lastPercent = -1
                    while (input.read(buffer).also { count = it } >= 0) {
                        if (count == 0) continue
                        out.write(buffer, 0, count)
                        downloaded += count
                        val percent = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else -1
                        if (percent != lastPercent && (percent < 0 || percent == 100 || percent % 5 == 0)) {
                            lastPercent = percent
                            val description = if (percent >= 0) "$percent% · ${formatBytes(downloaded)} of ${formatBytes(total)}" else formatBytes(downloaded)
                            setForeground(createForegroundInfo(notificationId, "Downloading ${artifact.uppercase()}", percent, true, description))
                        }
                    }
                    out.fd.sync()
                }
            }
            if (downloaded == 0L) throw IllegalStateException("The server returned an empty file.")
            if (output.exists()) output.delete()
            if (!temp.renameTo(output)) throw IllegalStateException("Could not save the downloaded file.")
            BuildNotifications.completed(applicationContext, notificationId, output, artifact)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            temp.delete()
            NotificationManagerCompat.from(applicationContext).cancel(notificationId)
            BuildNotifications.show(applicationContext, "failed-$notificationId", "Download failed", friendlyDownloadError(error), false)
            Result.failure()
        } finally {
            connection?.disconnect()
        }
    }

    private fun createForegroundInfo(id: Int, title: String, progress: Int, ongoing: Boolean, description: String = "Downloading to /App Compiler") : ForegroundInfo {
        BuildNotifications.ensureChannel(applicationContext)
        val builder = NotificationCompat.Builder(applicationContext, BuildNotifications.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_compiler)
            .setContentTitle(title)
            .setContentText(description)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setContentIntent(BuildNotifications.openBuilds(applicationContext, id))
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (progress >= 0) builder.setProgress(100, progress, false)
        val buildId = inputData.getString("build_id") ?: ""
        val artifact = inputData.getString("artifact") ?: "apk"
        val pauseIntent = PendingIntent.getBroadcast(applicationContext, buildId.hashCode() xor artifact.hashCode(),
            Intent(applicationContext, DownloadActionReceiver::class.java).setAction(DownloadActionReceiver.ACTION_PAUSE)
                .putExtra("build_id", buildId).putExtra("artifact", artifact), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val cancelIntent = PendingIntent.getBroadcast(applicationContext, (buildId + artifact).hashCode(),
            Intent(applicationContext, DownloadActionReceiver::class.java).setAction(DownloadActionReceiver.ACTION_CANCEL)
                .putExtra("build_id", buildId).putExtra("artifact", artifact), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        builder.addAction(android.R.drawable.ic_media_pause, "Pause", pauseIntent)
        builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)
        val notification = builder.build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else ForegroundInfo(id, notification)
    }
}

/**
 * Schedules automatic artifact downloads after a successful remote build.
 * Unique work prevents duplicate downloads when status polling is resumed.
 */
object BuildDownloads {
    fun enqueue(context: Context, buildId: String, files: List<String>) {
        val folder = File(Environment.getExternalStorageDirectory(), "App Compiler")
        files.filter { it == "apk" || it == "aab" }.forEach { artifact ->
            val output = File(folder, "APKCompiler-${buildId.take(8)}.$artifact")
            if (output.isFile && output.length() > 0L) return@forEach

            val request = androidx.work.OneTimeWorkRequestBuilder<ArtifactDownloadWorker>()
                .setInputData(androidx.work.workDataOf("build_id" to buildId, "artifact" to artifact))
                .addTag("download-$buildId-$artifact")
                .setBackoffCriteria(
                    androidx.work.BackoffPolicy.EXPONENTIAL,
                    20,
                    java.util.concurrent.TimeUnit.SECONDS
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "auto-download-$buildId-$artifact",
                androidx.work.ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}

object BuildNotifications {
    const val CHANNEL_ID = "apk_compiler_downloads"
    private const val CHANNEL_NAME = "Build and download updates"

    const val ALERT_CHANNEL_ID = "apk_compiler_alerts_v2"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Download progress for APK/AAB files"
                })
            }
            if (manager.getNotificationChannel(ALERT_CHANNEL_ID) == null) {
                manager.createNotificationChannel(NotificationChannel(ALERT_CHANNEL_ID, "Build, download and crash alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Build started, finished builds, downloads and crash reports"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 180, 100, 180)
                })
            }
        }
    }

    /** Tapping a notification opens the app on the Builds page. */
    fun openBuilds(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_PAGE, "builds")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    @Suppress("DEPRECATION")
    fun vibrate(context: Context) {
        try {
            val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
            else vibrator.vibrate(180)
        } catch (_: Exception) { }
    }

    fun cancel(context: Context, key: String) {
        val id = key.hashCode().let { if (it == Int.MIN_VALUE) 1 else kotlin.math.abs(it) }
        NotificationManagerCompat.from(context).cancel(id)
    }

    fun show(context: Context, key: String, title: String, message: String, ongoing: Boolean, progress: Int? = null) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val id = key.hashCode().let { if (it == Int.MIN_VALUE) 1 else kotlin.math.abs(it) }
        val builder = NotificationCompat.Builder(context, if (ongoing) CHANNEL_ID else ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_compiler)
            .setContentTitle(title).setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openBuilds(context, id))
            .setAutoCancel(!ongoing).setOngoing(ongoing).setOnlyAlertOnce(true)
            .setPriority(if (ongoing) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
        if (progress != null) builder.setProgress(100, progress, false)
        NotificationManagerCompat.from(context).notify(id, builder.build())
        vibrate(context)
    }

    fun paused(context: Context, buildId: String, artifact: String) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val id = (buildId.hashCode() xor artifact.hashCode()).let { if (it == Int.MIN_VALUE) 1 else kotlin.math.abs(it) }
        val resume = PendingIntent.getBroadcast(context, id + 1,
            Intent(context, DownloadActionReceiver::class.java).setAction(DownloadActionReceiver.ACTION_RESUME)
                .putExtra("build_id", buildId).putExtra("artifact", artifact), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val cancel = PendingIntent.getBroadcast(context, id + 2,
            Intent(context, DownloadActionReceiver::class.java).setAction(DownloadActionReceiver.ACTION_CANCEL)
                .putExtra("build_id", buildId).putExtra("artifact", artifact), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_compiler).setContentTitle("Download paused")
            .setContentText("${artifact.uppercase()} · ${formatBytes(partialFile(context, buildId, artifact).length())} saved")
            .setContentIntent(openBuilds(context, id))
            .setOngoing(false).setAutoCancel(false).setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_media_play, "Resume", resume)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancel).build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    fun completed(context: Context, id: Int, file: File, artifact: String) {
        ensureChannel(context)
        val mime = if (artifact == "apk") "application/vnd.android.package-archive" else "application/octet-stream"
        val openFile: PendingIntent? = try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            PendingIntent.getActivity(context, id + 7, view, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        } catch (_: Exception) { null }
        val builder = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_compiler)
            .setContentTitle("Download finished")
            .setContentText("${file.name} · Tap to view in Builds")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${file.name} was saved to ${file.parentFile?.absolutePath}. Tap to open the Builds page."))
            .setContentIntent(openBuilds(context, id))
            .setAutoCancel(true).setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        if (openFile != null) {
            builder.addAction(android.R.drawable.ic_menu_view, if (artifact == "apk") "Install" else "Open", openFile)
        }
        if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(java.util.Locale.US, "%.1f KB", kb)
    return String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
}


private fun partialFile(context: Context, id: String, artifact: String): File {
    val folder = File(Environment.getExternalStorageDirectory(), "App Compiler")
    return File(folder, "APKCompiler-${id.take(8)}.$artifact.part")
}

class DownloadActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("build_id") ?: return
        val artifact = intent.getStringExtra("artifact") ?: return
        if (artifact != "apk" && artifact != "aab") return
        val tag = "download-$id-$artifact"
        val work = WorkManager.getInstance(context)
        when (intent.action) {
            ACTION_PAUSE -> {
                val pending = goAsync()
                work.cancelAllWorkByTag(tag).result.addListener({
                    BuildNotifications.paused(context, id, artifact)
                    pending.finish()
                }, ContextCompat.getMainExecutor(context))
            }
            ACTION_RESUME -> {
                val request = androidx.work.OneTimeWorkRequestBuilder<ArtifactDownloadWorker>()
                    .setInputData(androidx.work.workDataOf("build_id" to id, "artifact" to artifact))
                    .addTag(tag)
                    .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 20, java.util.concurrent.TimeUnit.SECONDS)
                    .build()
                work.enqueue(request)
            }
            ACTION_CANCEL -> {
                val pending = goAsync()
                work.cancelAllWorkByTag(tag).result.addListener({
                    partialFile(context, id, artifact).delete()
                    val notificationId = (id.hashCode() xor artifact.hashCode()).let { if (it == Int.MIN_VALUE) 1 else kotlin.math.abs(it) }
                    NotificationManagerCompat.from(context).cancel(notificationId)
                    pending.finish()
                }, ContextCompat.getMainExecutor(context))
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.appstudio.app.DOWNLOAD_PAUSE"
        const val ACTION_RESUME = "com.appstudio.app.DOWNLOAD_RESUME"
        const val ACTION_CANCEL = "com.appstudio.app.DOWNLOAD_CANCEL"
    }
}


private fun friendlyDownloadError(error: Throwable): String {
    var current: Throwable? = error
    while (current != null) {
        if (current is UnknownHostException || current is SocketTimeoutException || current is ConnectException) {
            return "Check your internet connection & try again"
        }
        current = current.cause
    }
    val message = error.message.orEmpty()
    if (message.contains("unable to resolve", true) || message.contains("no address associated", true) || message.contains("hostname", true)) {
        return "Check your internet connection & try again"
    }
    return message.ifBlank { "Could not download the artifact." }
}
