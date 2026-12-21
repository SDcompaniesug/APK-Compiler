package com.appstudio.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.appstudio.app.ui.AppRoot
import com.appstudio.app.ui.HostActions
import java.io.File
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity(), HostActions {
    private val vm: AppViewModel by viewModels()

    private lateinit var picker: ActivityResultLauncher<Array<String>>
    private lateinit var notifPermission: ActivityResultLauncher<String>
    private lateinit var storageSettings: ActivityResultLauncher<Intent>
    private lateinit var legacyStorage: ActivityResultLauncher<String>

    companion object {
        const val EXTRA_OPEN_PAGE = "open_page"
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getStringExtra(EXTRA_OPEN_PAGE) == "builds") {
            intent.removeExtra(EXTRA_OPEN_PAGE)
            vm.openBuilds()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) vm.setFile(contentResolver, uri)
        }
        notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) vm.showToast("Download notifications are disabled in Android settings")
        }
        storageSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
                vm.showToast("Storage access is needed to save files in App Compiler")
            } else ensureDownloadFolder()
            requestNotificationPermission()
        }
        legacyStorage = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) vm.showToast("Storage permission is needed to save downloads") else ensureDownloadFolder()
            requestNotificationPermission()
        }

        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) { AppRoot(vm, this) }
        }

        if (savedInstanceState == null) handleIntent(intent)
    }

    // ───────── HostActions ─────────
    override fun pickFile() {
        picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
    }

    override fun download(id: String, files: List<String>) {
        if (Build.VERSION.SDK_INT in 23..29 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            legacyStorage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            vm.showToast("Allow storage access, then tap download again")
            return
        }
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            vm.storageDialog = true
            return
        }
        files.forEach { startArtifactDownload(this, id, it) }
        vm.showToast("Download queued")
    }

    override fun openStorageSettings() {
        if (Build.VERSION.SDK_INT >= 30) {
            storageSettings.launch(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
    }

    override fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // ───────── helpers ─────────
    override fun requestFirstRunPermissions() {
        if (Build.VERSION.SDK_INT >= 30) {
            if (!Environment.isExternalStorageManager()) vm.storageDialog = true
            else { ensureDownloadFolder(); requestNotificationPermission() }
        } else {
            legacyStorage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    private fun ensureDownloadFolder() {
        try {
            val folder = File(Environment.getExternalStorageDirectory(), "App Compiler")
            if (!folder.exists()) folder.mkdirs()
        } catch (_: Exception) { }
    }
}

private fun startArtifactDownload(context: Context, id: String, file: String) {
    BuildDownloads.enqueue(context, id, listOf(file))
}
