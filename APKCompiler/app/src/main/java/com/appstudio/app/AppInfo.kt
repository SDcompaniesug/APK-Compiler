package com.appstudio.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Environment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

/** App name + launcher icon of a build, read from the downloaded APK or from the backend. */
data class ArchiveAppInfo(val name: String, val icon: Bitmap?, val filePath: String?)

fun readDownloadedApp(id: String, pm: PackageManager): ArchiveAppInfo? {
    val file = File(Environment.getExternalStorageDirectory(), "App Compiler/APKCompiler-${id.take(8)}.apk")
    if (!file.isFile) return null
    return try {
        val info = pm.getPackageArchiveInfo(file.absolutePath, 0) ?: return null
        val appInfo = info.applicationInfo ?: return null
        appInfo.sourceDir = file.absolutePath
        appInfo.publicSourceDir = file.absolutePath
        val label = appInfo.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: "Android application"
        ArchiveAppInfo(label, drawableToBitmap(appInfo.loadIcon(pm)), file.absolutePath)
    } catch (_: Exception) { null }
}

fun readBuildAppInfo(name: String?, iconBytes: ByteArray?): ArchiveAppInfo? {
    val bitmap = try {
        if (iconBytes == null) null else BitmapFactory.decodeByteArray(iconBytes, 0, iconBytes.size)
    } catch (_: Exception) { null }
    if (name.isNullOrBlank() && bitmap == null) return null
    return ArchiveAppInfo(name?.takeIf { it.isNotBlank() } ?: "Android application", bitmap, null)
}

private fun drawableToBitmap(drawable: Drawable): Bitmap? = try {
    val w = drawable.intrinsicWidth.coerceIn(1, 256)
    val h = drawable.intrinsicHeight.coerceIn(1, 256)
    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        val canvas = Canvas(it)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(canvas)
    }
} catch (_: Exception) { null }

fun installDownloadedApk(context: Context, path: String, onError: (String) -> Unit) {
    try {
        val file = File(path)
        if (!file.isFile) throw IllegalStateException("Downloaded APK could not be found.")
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (e: Exception) {
        onError(e.message ?: "Could not open the APK installer.")
    }
}

/** Loads app info for a build; reloads after the APK download finishes. */
@Composable
fun rememberAppInfo(b: BuildItem): ArchiveAppInfo? {
    val ctx = LocalContext.current
    var info by remember(b.id) { mutableStateOf<ArchiveAppInfo?>(null) }
    val apkStates by WorkManager.getInstance(ctx).getWorkInfosByTagFlow("download-${b.id}-apk")
        .map { list -> list.count { it.state == WorkInfo.State.SUCCEEDED } }
        .distinctUntilChanged().collectAsState(initial = 0)
    LaunchedEffect(b.id, b.appName, b.iconAvailable, apkStates) {
        val loaded = withContext(Dispatchers.IO) {
            readDownloadedApp(b.id, ctx.packageManager)
                ?: if (b.iconAvailable) readBuildAppInfo(b.appName, Api.fetchAppIcon(b.id)) else readBuildAppInfo(b.appName, null)
        }
        if (loaded != null) info = loaded
    }
    return info
}
