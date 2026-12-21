package com.appstudio.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.appstudio.app.*
import com.appstudio.app.R

// ───────────────────────── HOME ─────────────────────────
@Composable
fun HomeScreen(vm: AppViewModel, onPick: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 28.dp)) {
        Column(Modifier.padding(horizontal = 18.dp)) {
            ProjectCard(vm, onPick)
            Sec("Build options")
            OptionsGrid(vm)
        }
        val completed = vm.builds.filter { it.state == "complete" }.take(12)
        if (completed.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 26.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Txt("Recent builds", 17f, p.ink, weight = 800, ls = -0.01f)
                LinkBtn("View all") { vm.go("builds") }
            }
            RecentRail(vm, completed)
        }
    }
}

@Composable
private fun ProjectCard(vm: AppViewModel, onPick: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.padding(top = 14.dp).fillMaxWidth().card(p).padding(16.dp)) {
        val ds = RoundedCornerShape(8.dp)
        Row(
            Modifier.fillMaxWidth().clip(ds).background(p.soft).dashedBorder(p.aline, 8.dp)
                .clickable(onClick = onPick).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(9.dp)).background(Ui.surface), contentAlignment = Alignment.Center) {
                Ic("file", 22.dp, p.accent)
            }
            Column(Modifier.weight(1f)) {
                Txt("Project ZIP", 15f, p.ink, weight = 700)
                Txt("Android Studio, AIDE or Flutter project", 12f, p.muted, Modifier.padding(top = 2.dp), lh = 1.4f)
                Txt(vm.fileName ?: "Choose a project ZIP", 12f, p.ink, Modifier.padding(top = 6.dp), 700)
            }
        }
        Row(
            Modifier.padding(top = 14.dp).fillMaxWidth().clip(ds).background(p.bg).padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            Txt("Output", 13f, p.muted)
            Txt(LABELS[vm.out] ?: vm.out, 14f, p.accent, weight = 800)
        }
        Hint("ZIP limit 50 MB. Release builds need signing configuration in your project.", Modifier.padding(top = 10.dp))
        PrimaryButton(
            if (vm.busy) (if (vm.uploading) "Uploading / starting build…" else "Build in progress…") else "Start build",
            "cloud_upload", enabled = !vm.busy
        ) { vm.startBuild() }
        if (vm.progressVisible) {
            val frac by animateFloatAsState(vm.progress, tween(300, easing = LinearEasing), label = "prog")
            Column(Modifier.padding(top = 14.dp)) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(p.soft)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(p.accent))
                }
                Txt(vm.progressText, 12f, p.muted, Modifier.padding(top = 6.dp))
            }
        }
        if (vm.buildError.isNotEmpty()) Hint(vm.buildError, Modifier.padding(top = 10.dp), Ui.formError)
    }
}

@Composable
private fun OptionsGrid(vm: AppViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OUT_OPTS.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { o -> OptionCard(o, vm, Modifier.weight(1f).fillMaxHeight()) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OptionCard(o: OutOpt, vm: AppViewModel, modifier: Modifier) {
    val p = LocalPalette.current
    val sel = vm.out == o.key
    val s = RoundedCornerShape(10.dp)
    Column(
        modifier.clip(s)
            .background(if (sel) lerp(Ui.surface, p.soft, 0.45f) else Ui.surface)
            .border(if (sel) 2.dp else 1.dp, if (sel) p.accent else p.line, s)
            .clickable { vm.selectOut(o.key) }.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconChip(o.icon, 36.dp)
        Txt(LABELS[o.key] ?: o.key, 14f, p.ink, weight = 800)
        Txt(o.desc, 11f, p.muted, lh = 1.35f)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentRail(vm: AppViewModel, list: List<BuildItem>) {
    val st = rememberLazyListState()
    LazyRow(
        state = st, flingBehavior = rememberSnapFlingBehavior(st),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) { items(list, key = { it.id }) { BuildCard(vm, it) } }
}

@Composable
fun AppIconBox(info: ArchiveAppInfo?, size: Dp, radius: Dp) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(radius)
    val icon = info?.icon
    if (icon != null) {
        Image(icon.asImageBitmap(), null, Modifier.size(size).clip(shape))
    } else {
        Box(Modifier.size(size).clip(shape).background(p.soft), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_app_logo_foreground), null, Modifier.size(size * 0.74f))
        }
    }
}

@Composable
private fun BuildCard(vm: AppViewModel, b: BuildItem) {
    val p = LocalPalette.current
    val info = rememberAppInfo(b)
    val name = info?.name ?: b.appName ?: vm.buildName(b.id)
    val s = RoundedCornerShape(10.dp)
    Column(
        Modifier.width(158.dp).heightIn(min = 150.dp)
            .shadow(6.dp, s, ambientColor = p.accent.copy(alpha = 0.10f), spotColor = p.accent.copy(alpha = 0.10f))
            .background(
                Brush.linearGradient(
                    listOf(Color.White, lerp(Color.White, p.soft, 0.48f)),
                    start = Offset(0f, 0f), end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                ), s
            )
            .border(1.dp, lerp(p.line, p.aline, 0.52f), s)
            .clickable { vm.go("builds") }
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            AppIconBox(info, 54.dp, 16.dp)
            Ic("chev", 14.dp, p.muted.copy(alpha = 0.75f))
        }
        Txt(name, 13f, p.ink, weight = 700, maxLines = 1)
        Txt(LABELS[b.outputKind] ?: b.outputKind.ifEmpty { "Android build" }, 11f, p.muted, Modifier.padding(bottom = 6.dp), maxLines = 1)
        StatusLabel(b.state, 12f)
    }
}

// ───────────────────────── PAGES ─────────────────────────
@Composable
private fun Page(bottom: Dp = 28.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = bottom),
        content = content
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BuildsScreen(vm: AppViewModel) {
    val p = LocalPalette.current
    Page {
        if (vm.loading) {
            LinearProgressIndicator(Modifier.padding(top = 4.dp).fillMaxWidth(), color = p.accent, trackColor = p.soft)
        }
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            when {
                !vm.buildsLoaded -> Hint("Loading build history…")
                vm.buildsError != null -> Hint(vm.buildsError ?: "", color = Ui.formError)
                vm.builds.isEmpty() -> Column(
                    Modifier.fillMaxWidth().padding(top = 38.dp, bottom = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(p.soft), contentAlignment = Alignment.Center) {
                        Ic("layers", 34.dp, p.accent)
                    }
                    Txt("No builds yet", 17f, p.ink, Modifier.padding(top = 15.dp), 700)
                    Txt("Your compiled apps will appear here.", 13f, p.muted, Modifier.padding(top = 5.dp))
                }
                else -> vm.builds.forEach { BuildRow(vm, it) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BuildRow(vm: AppViewModel, b: BuildItem) {
    val p = LocalPalette.current
    val host = LocalHost.current
    val ctx = LocalContext.current
    val info = rememberAppInfo(b)
    val name = info?.name ?: b.appName ?: vm.buildName(b.id)
    Row(
        Modifier.fillMaxWidth().card(p)
            .combinedClickable(onClick = {}, onLongClick = { vm.deleteTarget = b })
            .padding(horizontal = 13.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconBox(info, 50.dp, 12.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Txt(name, 14f, p.ink, weight = 800, maxLines = 1)
            val total = b.sizes.values.sum()
            val kinds = b.files.joinToString(" + ") { it.uppercase() }.ifBlank { (LABELS[b.outputKind] ?: b.outputKind).ifBlank { "Android build" } }
            Txt((if (total > 0) formatFileSize(total) + "  ·  " else "") + kinds, 11f, p.muted, maxLines = 1)
            StatusLabel(b.state)
            if (b.state == "queued" || b.state == "building") {
                Txt("Cancel build", 11f, Ui.danger,
                    Modifier.clickable { vm.deleteTarget = b }.padding(vertical = 5.dp), 800)
            }
            val local = info?.filePath
            if (local != null) {
                Txt(
                    "Install", 11f, p.accent,
                    Modifier.clickable { installDownloadedApk(ctx, local) { vm.showToast(it) } }.padding(vertical = 4.dp), 700
                )
            }
            if (b.error.isNotEmpty()) Txt(b.error, 10f, Ui.formError, maxLines = 2)
        }
        DlButton(40.dp, b.files.isNotEmpty()) { host.download(b.id, b.files) }
    }
}

private class AboutLink(val route: String, val title: String, val subtitle: String, val icon: String)

@Composable
private fun SectionHeading(text: String, top: Dp = 22.dp) {
    Txt(text, 17f, LocalPalette.current.ink, Modifier.padding(top = top, bottom = 12.dp), 800)
}

@Composable
private fun SelectRow(title: String, sub: String, selected: String, options: List<String>, onSelect: (String) -> Unit) {
    val p = LocalPalette.current
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { expanded = true }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(title, 14f, p.ink, weight = 700)
            Txt(sub, 12f, p.muted)
        }
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(selected, 13f, p.muted)
                Ic("chev", 17.dp, p.muted, Modifier.rotate(90f))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = Ui.surface) {
                options.forEach { o ->
                    DropdownMenuItem(text = { Txt(o, 14f, p.ink) }, onClick = { onSelect(o); expanded = false })
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(title, 14f, p.ink, weight = 700)
            Txt(sub, 12f, p.muted)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.accent)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val p = LocalPalette.current
    val host = LocalHost.current
    Page(bottom = 6.dp) {

        SectionHeading("Account", 6.dp)
        Group {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) {
                    Txt(initials(vm.userName.ifBlank { vm.userEmail }), 16f, Color.White, weight = 800)
                }
                Column(Modifier.weight(1f)) {
                    Txt(vm.userName.ifBlank { "Signed in" }, 14f, p.ink, weight = 700, maxLines = 1)
                    Txt(vm.userEmail, 12f, p.muted, maxLines = 1)
                }
            }
            Divider1()
            Row(
                Modifier.fillMaxWidth().clickable { vm.signOutDialog = true }.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Ic("logout", 20.dp, Ui.danger)
                Txt("Sign out", 14f, Ui.danger, weight = 700)
            }
        }

        SectionHeading("Build preferences")
        Group {
            SelectRow("Default output", "Preferred artifact format", vm.format, listOf("APK", "AAB", "APK + AAB")) { vm.updateFormat(it) }
            Divider1()
            SelectRow("Default build type", "Debug or release", vm.type, listOf("Debug", "Release")) { vm.updateType(it) }
            Divider1()
            SwitchRow("Remember selection", "Keep your last build format", vm.remember) { vm.updateRemember(it) }
        }

        SectionHeading("Appearance")
        Group {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconChip("palette")
                    Column {
                        Txt("Color theme", 14f, p.ink, weight = 700)
                        Txt("Changes the accent across the app", 12f, p.muted)
                    }
                }
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Palettes.all.forEach { t ->
                        val selected = vm.theme == t.key
                        val chip = RoundedCornerShape(8.dp)
                        Row(
                            Modifier.clip(chip).background(if (selected) p.soft else Ui.surface)
                                .border(if (selected) 2.dp else 1.dp, if (selected) p.accent else p.line2, chip)
                                .selectable(selected = selected, role = Role.RadioButton) { vm.updateTheme(t.key) }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(t.accent))
                            Txt(t.name, 13f, p.ink, weight = 700)
                        }
                    }
                }
            }
        }

        SectionHeading("Notifications")
        Group {
            SwitchRow("Build notifications", "Show build completion and failure", vm.notifOn) { on ->
                vm.setNotifications(on)
                if (on) host.requestNotificationPermission()
            }
        }

        SectionHeading("About")
        Group {
            val links: List<AboutLink> = listOf(
                AboutLink("about", "About app", "Version 1.2.2 · What the app does", "info"),
                AboutLink("credits", "Developer credits", "People behind APK Compiler", "user"),
                AboutLink("terms", "Terms and conditions", "Usage rules and responsibilities", "doc"),
                AboutLink("privacy", "Privacy policy", "How project data is handled", "lock")
            )
            links.forEachIndexed { i, link ->
                val route = link.route
                val icon = link.icon
                if (i > 0) Divider1()
                Row(
                    Modifier.fillMaxWidth().clickable { vm.go(route) }.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(p.soft), contentAlignment = Alignment.Center) {
                        Ic(icon, 20.dp, p.accent)
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Txt(link.title, 14f, p.ink, weight = 700)
                        Txt(link.subtitle, 11f, p.muted)
                    }
                    Ic("chev", 14.dp, p.muted)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt("APK Compiler", 15f, p.ink, weight = 800)
            Txt("Version 1.2.2", 12f, p.muted, Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
fun NotificationsScreen(vm: AppViewModel) {
    val p = LocalPalette.current
    Page {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (vm.notifications.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(p.soft), contentAlignment = Alignment.Center) {
                        Ic("bell", 32.dp, p.accent)
                    }
                    Txt("No notifications yet", 17f, p.ink, Modifier.padding(top = 15.dp), 700)
                    Txt("Build updates will appear here.", 13f, p.muted, Modifier.padding(top = 5.dp))
                }
            }
            vm.notifications.forEachIndexed { i, n -> NotificationCard(n) { vm.readNotif(i) } }
        }
    }
}

@Composable
private fun NotificationCard(n: Notif, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(22.dp)
    val (icon, chip) = when (n.type) {
        "ok" -> "ok" to "BUILD COMPLETED"
        "wait" -> "clock" to "BUILD FAILED"
        else -> "bell" to "ANNOUNCEMENT"
    }
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Ui.surface)
            .border(1.dp, if (n.read) p.line else p.aline, shape)
            .clickable(onClick = onClick).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(p.soft), contentAlignment = Alignment.Center) {
            Ic(icon, 23.dp, p.accent)
        }
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Txt(n.title, 15.5f, p.ink, Modifier.weight(1f), 800, lh = 1.25f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!n.read) Box(Modifier.size(7.dp).clip(CircleShape).background(p.accent))
                    Txt(n.time, 12f, p.muted)
                }
            }
            Txt(n.body, 13f, p.muted, Modifier.padding(top = 6.dp), lh = 1.5f)
            Txt(
                chip, 11f, p.accent,
                Modifier.padding(top = 12.dp).clip(CircleShape).background(p.soft).padding(horizontal = 14.dp, vertical = 7.dp),
                800, ls = 0.04f
            )
        }
    }
}

// ───────────────────────── INFO PAGES ─────────────────────────
@Composable
private fun DocHero(icon: String, heading: String, subtitle: String) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(66.dp).clip(RoundedCornerShape(18.dp)).background(p.soft), contentAlignment = Alignment.Center) {
            Ic(icon, 32.dp, p.accent)
        }
        Txt(heading, 21f, p.ink, Modifier.padding(top = 14.dp), 800, align = TextAlign.Center)
        if (subtitle.isNotBlank()) {
            Txt(subtitle, 13f, p.muted, Modifier.padding(top = 6.dp, start = 8.dp, end = 8.dp), lh = 1.54f, align = TextAlign.Center)
        }
    }
}

@Composable
private fun DocSection(heading: String, points: List<String>) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp)) {
        Txt(heading, 15f, p.ink, Modifier.padding(bottom = 8.dp), 800)
        Column(Modifier.fillMaxWidth().card(p, 12.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            points.forEach {
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(p.accent))
                    Txt(it, 13f, p.muted, Modifier.padding(start = 10.dp), lh = 1.54f)
                }
            }
        }
    }
}

@Composable
fun AboutScreen() = Page {
    DocHero("info", "APK Compiler", "")
    DocSection("What you can do", listOf(
        "Upload Android Studio, AIDE or Flutter project ZIP files.",
        "Create debug or release APK and AAB builds.",
        "Track build progress and access your build history.",
        "Download generated artifacts to your App Compiler folder."
    ))
    DocSection("Build requirements", listOf(
        "Project ZIP files may be up to 50 MB.",
        "Release builds require a valid signing configuration.",
        "Build completion and download updates can appear as Android notifications."
    ))
    DocSection("Application details", listOf(
        "Application: APK Compiler",
        "Package: com.appstudio.app",
        "Version: 1.2.0",
        "Build service: APK Compiler cloud backend"
    ))
}

@Composable
fun CreditsScreen() {
    val ctx = LocalContext.current
    Page {
        DocHero("user", "Connect with us", "")
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ContactButton("Telegram", R.drawable.ic_telegram, Color(0xFFEAF4FF), Color(0xFF2375C9), Modifier.weight(1f)) {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/androidcus")))
            }
            ContactButton("WhatsApp", R.drawable.ic_whatsapp, Color(0xFFEAF7EF), Color(0xFF23834A), Modifier.weight(1f)) {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/+256708562567")))
            }
        }
    }
}

@Composable
private fun ContactButton(label: String, icon: Int, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(58.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(icon), null, Modifier.size(23.dp))
        Txt(label, 13f, fg, Modifier.padding(start = 8.dp), 700)
    }
}

@Composable
fun TermsScreen() = Page {
    DocHero("doc", "Using APK Compiler", "Please review these terms before uploading a project.")
    DocSection("1. Your projects", listOf(
        "You retain ownership of the projects and source code you upload.",
        "Only upload projects you own or are authorized to use and compile."
    ))
    DocSection("2. Acceptable use", listOf(
        "Do not upload malware, unlawful software, or material that infringes another person's rights.",
        "Do not attempt to disrupt, exploit, or gain unauthorized access to the build service."
    ))
    DocSection("3. Builds and availability", listOf(
        "Builds may queue, take time, or fail because of project configuration or unavailable dependencies.",
        "The maximum project ZIP size is 50 MB.",
        "Release builds require signing configuration supplied by you."
    ))
    DocSection("4. Signing credentials", listOf(
        "You are responsible for protecting keystores, signing keys, and passwords included in your project.",
        "Do not upload credentials unless you understand how they are used by your build."
    ))
    DocSection("5. Service changes", listOf("Features, limits, and availability may change as the service is maintained."))
}

@Composable
fun PrivacyScreen() = Page {
    DocHero("lock", "Project Data", "")
    DocSection("1. Information processed", listOf(
        "The project ZIP you choose to upload.",
        "Your selected output type, build status, error details, and generated APK/AAB artifacts."
    ))
    DocSection("2. How information is used", listOf(
        "Project files are transferred to the build backend to run the build you requested.",
        "Build records and artifacts are used to show your build history and provide downloads."
    ))
    DocSection("3. Storage and retention", listOf(
        "Build records and generated artifacts are stored by the backend service.",
        "Temporary uploads and build artifacts may be retained according to backend cleanup and retention settings.",
        "Downloaded files are saved locally in /storage/emulated/0/App Compiler.",
        "If the app crashes, a crash log is saved locally in /storage/emulated/0/App Compiler/crash logs and is never uploaded."
    ))
    DocSection("4. Your choices", listOf(
        "You can delete builds from the Builds page; deletion removes the backend record and stored artifacts.",
        "You can disable build notifications in Settings and Android system settings.",
        "Avoid uploading secrets or private source files that are not required for compilation."
    ))
}
