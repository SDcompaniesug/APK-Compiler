package com.appstudio.app

import android.Manifest
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves a crash log to  /storage/emulated/0/App Compiler/crash logs  (falls back to the app's own
 * external folder when storage access has not been granted) and raises a notification.
 * Tapping the notification opens the crash log file.
 */
object CrashReporter {
    private const val PREFS = "apkcompiler_crash"
    private const val KEY_PENDING = "pending_path"
    private const val NOTIFICATION_ID = 9001

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val file = writeLog(app, thread, error)
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PENDING, file.absolutePath).commit()
                notifyCrash(app, file)
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, error)
        }
        notifyPending(app)
    }

    /** Called on the next launch so the notification is guaranteed even if the crash handler was cut short. */
    private fun notifyPending(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val path = prefs.getString(KEY_PENDING, null) ?: return
        prefs.edit().remove(KEY_PENDING).apply()
        val file = File(path)
        if (file.isFile) notifyCrash(context, file)
    }

    fun logsDir(context: Context): File {
        try {
            val primary = File(Environment.getExternalStorageDirectory(), "App Compiler/crash logs")
            if ((primary.exists() || primary.mkdirs()) && primary.canWrite()) return primary
        } catch (_: Throwable) { }
        val fallback = File(context.getExternalFilesDir(null) ?: context.filesDir, "crash logs")
        fallback.mkdirs()
        return fallback
    }

    private fun writeLog(context: Context, thread: Thread, error: Throwable): File {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(logsDir(context), "crash-$stamp.txt")
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        file.writeText(
            "APK Compiler crash log\n" +
                "Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}\n" +
                "Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                "Package: ${context.packageName}\n" +
                "Device: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
                "Thread: ${thread.name}\n\n" + trace
        )
        return file
    }

    private fun notifyCrash(context: Context, file: File) {
        BuildNotifications.ensureChannel(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val folder = file.parentFile ?: logsDir(context)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", folder)
        val openFolder = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "resource/folder")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val pending = PendingIntent.getActivity(
            context, NOTIFICATION_ID, openFolder, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, BuildNotifications.ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_compiler)
            .setContentTitle("APK Compiler encountered a problem")
            .setContentText("A crash report was saved. Tap to open the crash logs folder.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("A report was saved in ${file.parentFile?.absolutePath}. Tap to open the crash logs folder."))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        BuildNotifications.vibrate(context)
    }
}
