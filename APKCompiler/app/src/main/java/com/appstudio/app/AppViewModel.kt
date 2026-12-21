package com.appstudio.app

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    // ---- navigation ----
    val stack = mutableStateListOf("home")
    val current: String get() = stack.last()

    // ---- preferences ----
    var theme by mutableStateOf(store.theme)
    var format by mutableStateOf(store.format)
    var type by mutableStateOf(store.type)
    var remember by mutableStateOf(store.remember)
    var out by mutableStateOf(if (store.remember) store.output else outputFor(store.format, store.type))
    var notifOn by mutableStateOf(store.notifications)
    var labels by mutableStateOf(store.labels)
    var onboardingDone by mutableStateOf(store.firstRunDone)
    var splashDone by mutableStateOf(false)
    fun finishOnboarding() { onboardingDone = true; store.firstRunDone = true }

    /** Opened from a notification tap. */
    fun openBuilds() {
        stack.clear()
        stack.add("home")
        stack.add("builds")
        viewModelScope.launch { refreshBuilds(true) }
    }

    // ---- build form (Home) ----
    var busy by mutableStateOf(false)
    var uploading by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)
    var progressText by mutableStateOf("")
    var buildError by mutableStateOf("")
    var fileName by mutableStateOf<String?>(null)
    private var fileUri: Uri? = null
    private var fileSize = 0L
    private var trackedId: String? = null
    val progressVisible: Boolean get() = busy

    // ---- data ----
    var builds by mutableStateOf<List<BuildItem>>(emptyList())
    var buildsLoaded by mutableStateOf(false)
    var buildsError by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    val notifications = mutableStateListOf<Notif>()
    val hasUnread: Boolean get() = notifications.any { !it.read }

    // ---- account / session ----
    // A saved refresh token is only a hint to check the server, never proof of login.
    var loggedIn by mutableStateOf(false)
    var authChecking by mutableStateOf(Auth.isLoggedIn)
    var authBusy by mutableStateOf(false)
    var authError by mutableStateOf("")
    var userName by mutableStateOf(Auth.userName.orEmpty())
    var userEmail by mutableStateOf(Auth.userEmail.orEmpty())
    var signOutDialog by mutableStateOf(false)

    // ---- dialogs ----
    var storageDialog by mutableStateOf(false)
    var deleteTarget by mutableStateOf<BuildItem?>(null)
    var deleting by mutableStateOf(false)

    // ---- toast ----
    var toastText by mutableStateOf("")
    var toastVisible by mutableStateOf(false)
    private var toastJob: Job? = null

    private val pollers = mutableSetOf<String>()
    private val cancelledBuildIds = mutableSetOf<String>()

    init {
        notifications.add(
            Notif(
                "info", "Welcome to APK Compiler",
                "Upload a project ZIP, choose an output and start your first build. Build updates will appear here.",
                "Welcome", store.welcomeSeen
            )
        )
        Auth.onSessionExpired = {
            viewModelScope.launch { endSession("Your session expired. Please sign in again.") }
        }
        if (Auth.isLoggedIn) {
            viewModelScope.launch {
                val verified = withContext(Dispatchers.IO) { Auth.refreshBlocking() }
                authChecking = false
                if (verified) {
                    loggedIn = true
                    userName = Auth.userName.orEmpty()
                    userEmail = Auth.userEmail.orEmpty()
                    refreshBuilds(true)
                } else {
                    loggedIn = false
                    if (Auth.isLoggedIn) authError = "Connect to the internet to verify your session, or sign in again."
                }
            }
        } else {
            authChecking = false
        }
    }

    // ================= account =================
    fun signIn(email: String, password: String) {
        if (authBusy) return
        authBusy = true
        authError = ""
        viewModelScope.launch {
            try { onAuthSuccess(Api.login(email, password)) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { authError = e.message ?: "Could not sign in." }
            authBusy = false
        }
    }

    fun signUp(name: String, email: String, password: String) {
        if (authBusy) return
        authBusy = true
        authError = ""
        viewModelScope.launch {
            try { onAuthSuccess(Api.register(name, email, password)) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { authError = e.message ?: "Could not create the account." }
            authBusy = false
        }
    }

    private suspend fun onAuthSuccess(r: AuthResult) {
        Auth.save(r.accessToken, r.refreshToken, r.name, r.email)
        userName = r.name
        userEmail = r.email
        authError = ""
        resetSessionState()
        loggedIn = true
        authChecking = false
        refreshBuilds(true)
    }

    fun signOut() {
        val rt = Auth.refreshToken
        viewModelScope.launch { Api.logout(rt) }   // revokes the refresh token on the server (best effort)
        endSession("")
    }

    private fun endSession(message: String) {
        Auth.clear()
        resetSessionState()
        loggedIn = false
        authChecking = false
        authError = message
    }

    private fun resetSessionState() {
        builds = emptyList()
        buildsLoaded = false
        buildsError = null
        loading = false
        busy = false
        uploading = false
        trackedId = null
        buildError = ""
        fileName = null
        fileUri = null
        deleteTarget = null
        labels = emptyMap()
        store.labels = emptyMap()
        notifications.removeAll { it.type != "info" }
        stack.clear()
        stack.add("home")
    }

    // ================= navigation =================
    fun go(v: String) {
        if (current != v) {
            stack.add(v)
            if (v == "builds") viewModelScope.launch { refreshBuilds(builds.isEmpty()) }
        }
    }

    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    fun tab(v: String) {
        stack.clear()
        stack.add("home")
        if (v != "home") stack.add(v)
        if (v == "builds") viewModelScope.launch { refreshBuilds(builds.isEmpty()) }
    }

    // ================= toast =================
    fun showToast(msg: String) {
        toastJob?.cancel()
        toastText = msg
        toastVisible = true
        toastJob = viewModelScope.launch { delay(2400); toastVisible = false }
    }

    // ================= settings =================
    fun selectOut(v: String) { out = v; store.output = v }
    fun updateTheme(k: String) { theme = k; store.theme = k }
    fun updateFormat(v: String) { format = v; store.format = v; selectOut(outputFor(format, type)) }
    fun updateType(v: String) { type = v; store.type = v; selectOut(outputFor(format, type)) }
    fun updateRemember(on: Boolean) { remember = on; store.remember = on }
    fun setNotifications(on: Boolean) { notifOn = on; store.notifications = on }

    // ================= in-app notifications =================
    fun readNotif(i: Int) {
        if (i in notifications.indices) notifications[i] = notifications[i].copy(read = true)
        store.welcomeSeen = true
    }
    fun readAll() {
        notifications.indices.forEach { notifications[it] = notifications[it].copy(read = true) }
        store.welcomeSeen = true
    }

    private fun buildEvent(id: String, ok: Boolean, err: String) {
        BuildNotifications.cancel(getApplication<Application>(), "build-start-$id")
        showToast(if (ok) "Build completed — downloading automatically" else "Build failed — see details in Builds")
        if (!notifOn) return
        val title = if (ok) "Build completed" else "Build failed"
        val body = if (ok) buildName(id) + " is ready to download." else err.ifBlank { "Build failed." }
        notifications.add(0, Notif(if (ok) "ok" else "wait", title, body, "Just now"))
        // Android system notification
        BuildNotifications.show(
            getApplication<Application>(), "build-$id", title,
            if (ok) "Your Android build is ready to download." else "Open Builds to review the failed build.", false
        )
    }

    // ================= builds =================
    fun buildName(id: String): String = labels[id] ?: ("Android Project " + id.take(5).uppercase())

    suspend fun refreshBuilds(showLoading: Boolean = false) {
        if (!loggedIn) return
        if (showLoading) loading = true
        try {
            val list = Api.builds()
            builds = list.sortedByDescending { it.createdAt }
            buildsError = null
            buildsLoaded = true
            list.filter { it.state == "queued" || it.state == "building" }.forEach { poll(it.id) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            buildsError = e.message ?: "Could not load build history"
            buildsLoaded = true
        }
        loading = false
    }

    fun refreshClicked() {
        viewModelScope.launch { refreshBuilds(true); showToast("Build list refreshed") }
    }

    private fun poll(id: String) {
        if (!pollers.add(id)) return
        viewModelScope.launch {
            try {
                while (loggedIn && id !in cancelledBuildIds) {
                    try {
                        val (state, err) = Api.status(id)
                        val tracked = id == trackedId
                        if (tracked) {
                            progressText = when (state) {
                                "complete" -> "Build completed"
                                "failed" -> "Build failed"
                                else -> "Building your Android project…"
                            }
                        }
                        refreshBuilds()
                        if (state == "complete" || state == "failed") {
                            if (state == "failed" && tracked) {
                                buildError = err.ifBlank { "Build failed" }
                            } else if (state == "complete") {
                                // Automatically save every completed artifact to /storage/emulated/0/App Compiler.
                                val completed = builds.firstOrNull { it.id == id }
                                if (completed != null && completed.files.isNotEmpty()) {
                                    BuildDownloads.enqueue(getApplication<Application>(), completed.id, completed.files)
                                }
                            }
                            buildEvent(id, state == "complete", err)
                            break
                        }
                        delay(5000)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        delay(8000)
                    }
                }
            } finally {
                pollers.remove(id)
                if (id == trackedId) { busy = false; trackedId = null }
            }
        }
    }

    fun confirmDelete() {
        val target = deleteTarget ?: return
        deleting = true
        if (target.state == "queued" || target.state == "building") cancelledBuildIds.add(target.id)
        viewModelScope.launch {
            try {
                // The authenticated backend stops the active sandbox before deleting its record/files.
                Api.deleteBuild(target.id)
                BuildNotifications.cancel(getApplication<Application>(), "build-start-${target.id}")
                builds = builds.filterNot { it.id == target.id }
                if (target.id == trackedId) { busy = false; uploading = false; trackedId = null }
                showToast(if (target.state == "queued" || target.state == "building") "Build cancelled and removed" else "Build deleted")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                cancelledBuildIds.remove(target.id)
                showToast(e.message ?: "Could not delete the build")
            }
            deleting = false
            deleteTarget = null
            refreshBuilds()
        }
    }

    // ================= file + start =================
    fun setFile(cr: ContentResolver, uri: Uri) {
        var name = "project.zip"
        var size = 0L
        cr.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val si = c.getColumnIndex(OpenableColumns.SIZE)
                if (ni >= 0) name = c.getString(ni) ?: name
                if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
            }
        }
        fileUri = uri
        fileSize = size
        fileName = if (name.endsWith(".zip", ignoreCase = true)) name else "Selected file (must be .zip)"
    }

    fun startBuild() {
        if (busy) return
        val uri = fileUri
        val name = fileName
        if (uri == null || name == null) { showToast("Choose a project ZIP first"); return }
        if (!name.endsWith(".zip", ignoreCase = true)) { showToast("Choose a .zip file"); return }
        if (fileSize > 50L * 1024 * 1024) { showToast("This ZIP is over the 50 MB limit"); return }

        busy = true
        uploading = true
        buildError = ""
        progress = 0f
        progressText = "Preparing secure upload…"
        viewModelScope.launch {
            try {
                val sign = Api.uploadUrl(name)
                Api.upload(getApplication<Application>().contentResolver, uri, fileSize, sign.uploadUrl) { f ->
                    progress = f * 0.75f
                    progressText = "Uploading project · ${(f * 100).roundToInt()}%"
                }
                progress = 0.82f
                progressText = "Starting Android build…"
                val jobId = Api.startBuild(sign.pathname, out)
                labels = labels + (jobId to name.replace(Regex("\\.zip$", RegexOption.IGNORE_CASE), ""))
                store.labels = labels
                uploading = false
                trackedId = jobId
                if (notifOn) {
                    notifications.add(0, Notif("info", "Build started", "$name is now being compiled.", "Just now"))
                    BuildNotifications.show(getApplication<Application>(), "build-start-$jobId", "Build started", "$name is now being compiled.", true)
                }
                poll(jobId)               // keeps polling until complete/failed, then clears `busy`
                showToast("Build started")
                go("builds")
                refreshBuilds()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                busy = false
                uploading = false
                trackedId = null
                val m = e.message ?: "Could not start build."
                buildError = m
                showToast(m)
            }
        }
    }
}
