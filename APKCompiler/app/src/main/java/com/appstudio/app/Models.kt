package com.appstudio.app

import androidx.compose.ui.graphics.Color
import kotlin.math.abs

data class BuildItem(
    val id: String,
    val state: String,
    val outputKind: String,
    val files: List<String>,
    val sizes: Map<String, Long>,
    val appName: String?,
    val iconAvailable: Boolean,
    val createdAt: String,
    val error: String
)

data class Notif(
    val type: String,   // ok | wait | info
    val title: String,
    val body: String,
    val time: String,
    val read: Boolean = false
)

val LABELS = mapOf(
    "apk" to "Debug APK",
    "aab" to "Debug AAB",
    "both" to "Debug APK + AAB",
    "release-apk" to "Release APK",
    "release-aab" to "Release AAB",
    "release-both" to "Release APK + AAB"
)

data class OutOpt(val key: String, val icon: String, val desc: String)

val OUT_OPTS = listOf(
    OutOpt("apk", "android", "Installable Android package"),
    OutOpt("aab", "inventory", "Android App Bundle"),
    OutOpt("both", "android", "Both files in one build"),
    OutOpt("release-apk", "android", "Signed, ready to share"),
    OutOpt("release-aab", "inventory", "Signed bundle for Google Play"),
    OutOpt("release-both", "android", "Both signed files")
)

val TITLES = mapOf(
    "builds" to "Builds",
    "settings" to "Settings",
    "notif" to "Notifications",
    "about" to "About app",
    "credits" to "Developer credits",
    "terms" to "Terms and conditions",
    "privacy" to "Privacy policy"
)

val MAIN_TABS = listOf("home", "builds", "settings")

fun outputFor(format: String, type: String): String =
    (if (type == "Release") "release-" else "") + when (format) {
        "AAB" -> "aab"
        "APK + AAB" -> "both"
        else -> "apk"
    }

fun stateText(s: String): String = when (s) {
    "complete" -> "Completed"
    "failed" -> "Failed"
    "queued" -> "Queued"
    "building" -> "Building"
    "" -> "Queued"
    else -> s
}

fun initials(n: String): String {
    val r = n.trim().split(Regex("[\\s_-]+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase()
    return r.ifEmpty { "AP" }
}

fun hueFor(n: String): Float {
    var h = 0
    for (c in n) h = (h + c.code) % 360
    return h.toFloat()
}

/** Same as CSS hsl(h 72% 48%) */
fun hsl(h: Float, s: Float, l: Float): Color {
    val c = (1 - abs(2 * l - 1)) * s
    val x = c * (1 - abs((h / 60f) % 2 - 1))
    val m = l - c / 2
    val (r, g, b) = when {
        h < 60 -> Triple(c, x, 0f)
        h < 120 -> Triple(x, c, 0f)
        h < 180 -> Triple(0f, c, x)
        h < 240 -> Triple(0f, x, c)
        h < 300 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(r + m, g + m, b + m)
}

fun formatFileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

fun colorFor(n: String): Color = hsl(hueFor(n), 0.72f, 0.48f)
