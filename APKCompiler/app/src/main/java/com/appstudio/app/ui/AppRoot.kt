package com.appstudio.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.appstudio.app.*

/** Things only the Activity can do (pickers, permissions, WorkManager downloads). */
interface HostActions {
    fun pickFile()
    fun download(id: String, files: List<String>)
    fun openStorageSettings()
    fun requestNotificationPermission()
    fun requestFirstRunPermissions()
}

val LocalHost = staticCompositionLocalOf<HostActions> { error("HostActions not provided") }

@Composable
fun AppRoot(vm: AppViewModel, host: HostActions) {
    val p = Palettes.byKey(vm.theme)
    BackHandler(enabled = vm.stack.size > 1) { vm.back() }

    val view = LocalView.current
    val onSplash = !vm.splashDone
    val onLogin = vm.splashDone && vm.onboardingDone && !vm.loggedIn   // gradient header -> light status icons
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            val c = WindowCompat.getInsetsController(window, view)
            c.isAppearanceLightStatusBars = !(onSplash || onLogin)
            c.isAppearanceLightNavigationBars = !onSplash
        }
    }
    LaunchedEffect(Unit) {
        delay(1500)
        vm.splashDone = true
    }

    CompositionLocalProvider(LocalPalette provides p, LocalHost provides host) {
        if (!vm.splashDone) {
            SplashScreen()
            return@CompositionLocalProvider
        }
        if (!vm.onboardingDone) {
            OnboardingScreen {
                vm.finishOnboarding()
                host.requestFirstRunPermissions()
            }
            return@CompositionLocalProvider
        }
        if (vm.authChecking) {
            Box(Modifier.fillMaxSize().background(p.bg), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(color = p.accent)
                    Txt("Verifying your session…", 14f, p.muted, weight = 600)
                }
            }
            return@CompositionLocalProvider
        }
        if (!vm.loggedIn) {
            LoginScreen(vm)
            return@CompositionLocalProvider
        }
        Box(Modifier.fillMaxSize().background(p.bg)) {
            Column(Modifier.fillMaxSize()) {
                TopBar(vm)
                Box(Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = vm.current,
                        transitionSpec = {
                            (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { (it * 0.03f).toInt() }) togetherWith fadeOut(tween(90))
                        },
                        label = "page"
                    ) { v ->
                        when (v) {
                            "home" -> HomeScreen(vm) { host.pickFile() }
                            "builds" -> BuildsScreen(vm)
                            "settings" -> SettingsScreen(vm)
                            "notif" -> NotificationsScreen(vm)
                            "about" -> AboutScreen()
                            "credits" -> CreditsScreen()
                            "terms" -> TermsScreen()
                            "privacy" -> PrivacyScreen()
                        }
                    }
                }
                if (vm.current in MAIN_TABS) BottomNav(vm)
            }
            AppDialogs(vm, host)
            AnimatedVisibility(
                visible = vm.toastVisible,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp, start = 20.dp, end = 20.dp).navigationBarsPadding(),
                enter = fadeIn(tween(200)) + slideInVertically(tween(200)) { 10 },
                exit = fadeOut(tween(200))
            ) {
                Txt(
                    vm.toastText, 13f, p.bg,
                    Modifier.clip(CircleShape).background(p.ink).padding(horizontal = 16.dp, vertical = 10.dp),
                    700, maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TopBar(vm: AppViewModel) {
    val p = LocalPalette.current
    val v = vm.current
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 66.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        if (v == "home") {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp)).background(p.accent), contentAlignment = Alignment.Center) {
                    Ic("box", 20.dp, androidx.compose.ui.graphics.Color.White)
                }
                Txt("APK Compiler", 19f, p.ink, weight = 800, ls = -0.02f)
            }
            IconBtn("bell", "Notifications", badge = vm.hasUnread) { vm.go("notif") }
        } else {
            IconBtn("back", "Back") { vm.back() }
            Txt(TITLES[v] ?: v, 20f, p.ink, Modifier.weight(1f), 800, maxLines = 1)
            if (v == "notif") LinkBtn("Mark all read") { vm.readAll() }
            if (v == "builds") IconBtn("refresh", "Refresh builds") { vm.refreshClicked() }
        }
    }
}

@Composable
private fun BottomNav(vm: AppViewModel) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color.White)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp)) {
            listOf(Triple("home", "Home", "home"), Triple("builds", "Builds", "layers"), Triple("settings", "Settings", "gear")).forEach { (k, label, icon) ->
                val sel = vm.current == k
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        // Reacts the instant a finger touches the tab (no release / slop wait) over the whole cell.
                        .pointerInput(k) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                vm.tab(k)
                            }
                        }
                        .semantics(mergeDescendants = true) {
                            role = Role.Tab
                            selected = sel
                            onClick { vm.tab(k); true }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Box(Modifier.clip(CircleShape).background(if (sel) p.soft else androidx.compose.ui.graphics.Color.Transparent).padding(horizontal = 20.dp, vertical = 4.dp)) {
                        Ic(icon, 22.dp, if (sel) p.accent else p.muted)
                    }
                    Txt(label, 11f, if (sel) p.accent else p.muted, Modifier.padding(top = 3.dp), weight = 600)
                }
            }
        }
    }
}

@Composable
private fun AppDialogs(vm: AppViewModel, host: HostActions) {
    val p = LocalPalette.current
    val target = vm.deleteTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { if (!vm.deleting) vm.deleteTarget = null },
            containerColor = Ui.surface,
            title = { Txt(if (target.state == "queued" || target.state == "building") "Cancel build?" else "Delete build?", 18f, p.ink, weight = 800) },
            text = {
                Txt(
                    if (target.state == "queued" || target.state == "building") "This stops the active build on the server and removes its build record and temporary files." else "This removes the build record and its stored APK/AAB files from the backend. This action cannot be undone.",
                    14f, p.muted, lh = 1.5f
                )
            },
            confirmButton = {
                TextButton(enabled = !vm.deleting, onClick = { vm.confirmDelete() }) {
                    Txt(if (vm.deleting) "Please wait…" else if (target.state == "queued" || target.state == "building") "Cancel build" else "Delete", 14f, Ui.danger, weight = 800)
                }
            },
            dismissButton = {
                TextButton(enabled = !vm.deleting, onClick = { vm.deleteTarget = null }) { Txt("Cancel", 14f, p.muted, weight = 700) }
            }
        )
    }
    if (vm.signOutDialog) {
        AlertDialog(
            onDismissRequest = { vm.signOutDialog = false },
            containerColor = Ui.surface,
            title = { Txt("Sign out?", 18f, p.ink, weight = 800) },
            text = { Txt("You will need to sign in again to view builds, start new builds or download files.", 14f, p.muted, lh = 1.5f) },
            confirmButton = {
                TextButton(onClick = { vm.signOutDialog = false; vm.signOut() }) { Txt("Sign out", 14f, Ui.danger, weight = 800) }
            },
            dismissButton = { TextButton(onClick = { vm.signOutDialog = false }) { Txt("Cancel", 14f, p.muted, weight = 700) } }
        )
    }
    if (vm.storageDialog) {
        AlertDialog(
            onDismissRequest = { vm.storageDialog = false },
            containerColor = Ui.surface,
            title = { Txt("Allow file access", 18f, p.ink, weight = 800) },
            text = {
                Txt(
                    "App Compiler saves downloaded APK and AAB files in /storage/emulated/0/App Compiler. Android requires you to allow file access for this folder.",
                    14f, p.muted, lh = 1.5f
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.storageDialog = false; host.openStorageSettings() }) {
                    Txt("Continue", 14f, p.accent, weight = 800)
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.storageDialog = false; host.requestNotificationPermission() }) {
                    Txt("Later", 14f, p.muted, weight = 700)
                }
            }
        )
    }
}
