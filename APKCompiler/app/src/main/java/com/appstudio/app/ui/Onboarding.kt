package com.appstudio.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// ───────────────────────── SPLASH ─────────────────────────
@Composable
fun SplashScreen() {
    val p = LocalPalette.current
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.g1, p.g2, p.g3))),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val shape = RoundedCornerShape(28.dp)
            Box(
                Modifier.size(96.dp).shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
                    .clip(shape).background(Color.White),
                contentAlignment = Alignment.Center
            ) { Ic("box", 50.dp, p.accent) }
            Txt("APK Compiler", 24f, Color.White, Modifier.padding(top = 22.dp), 800, ls = -0.02f)
            Txt("Build Android apps with confidence", 13f, Color.White.copy(alpha = 0.82f), Modifier.padding(top = 6.dp))
        }
        Txt(
            "Version 1.2.0", 11f, Color.White.copy(alpha = 0.7f),
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp), 600
        )
    }
}

// ───────────────────────── ONBOARDING (3 screens, first install) ─────────────────────────
private class OnboardPage(
    val step: String, val title: String, val text: String,
    val icon: String, val badgeA: String, val badgeB: String, val tips: List<String>
)

private val ONBOARD_PAGES = listOf(
    OnboardPage(
        "STEP 1 OF 3", "Pick your project",
        "Choose an Android Studio, AIDE or Flutter project exported as a ZIP file, straight from your phone.",
        "file", "upload", "box",
        listOf("ZIP files up to 50 MB", "Android Studio, AIDE or Flutter")
    ),
    OnboardPage(
        "STEP 2 OF 3", "Choose what to build",
        "Select a debug or release APK or AAB, then tap Start build. Your project is compiled in the cloud.",
        "sliders", "shield", "layers",
        listOf("Debug or release builds", "APK, AAB or both in one build")
    ),
    OnboardPage(
        "STEP 3 OF 3", "Track, download & install",
        "Follow every build on the Builds page. Finished files are saved to your App Compiler folder and you get a notification.",
        "download", "bell", "ok",
        listOf("Saved to /App Compiler", "Tap a notification to open Builds")
    )
)

@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val p = LocalPalette.current
    val pager = rememberPagerState(pageCount = { ONBOARD_PAGES.size })
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == ONBOARD_PAGES.lastIndex

    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.End) {
            Txt(
                "Skip", 14f, p.muted,
                Modifier.alpha(if (last) 0f else 1f).clickable(enabled = !last, onClick = onFinish).padding(horizontal = 14.dp, vertical = 12.dp), 600
            )
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i -> OnboardPageContent(ONBOARD_PAGES[i]) }
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 22.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 22.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                repeat(ONBOARD_PAGES.size) { i ->
                    val w by animateDpAsState(if (i == pager.currentPage) 22.dp else 7.dp, label = "dot")
                    Box(Modifier.padding(horizontal = 4.dp).size(w, 7.dp).clip(CircleShape).background(if (i == pager.currentPage) p.accent else p.line2))
                }
            }
            val s = RoundedCornerShape(10.dp)
            Row(
                Modifier.fillMaxWidth()
                    .shadow(10.dp, s, ambientColor = p.accent.copy(alpha = 0.28f), spotColor = p.accent.copy(alpha = 0.28f))
                    .background(p.accent, s).clip(s)
                    .clickable {
                        if (last) onFinish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    }.padding(vertical = 15.dp),
                horizontalArrangement = Arrangement.Center
            ) { Txt(if (last) "Get started" else "Continue", 15f, Color.White, weight = 700) }
        }
    }
}

@Composable
private fun OnboardPageContent(page: OnboardPage) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxSize().padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Illustration(page)
        Txt(page.step, 11f, p.accent, Modifier.padding(top = 30.dp), 800, ls = 0.08f)
        Txt(page.title, 24f, p.ink, Modifier.padding(top = 8.dp), 800, lh = 1.2f, ls = -0.02f, align = TextAlign.Center)
        Txt(page.text, 14f, p.muted, Modifier.padding(top = 12.dp, start = 6.dp, end = 6.dp), lh = 1.55f, align = TextAlign.Center)
        Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            page.tips.forEach { tip ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(p.soft), contentAlignment = Alignment.Center) { Ic("ok", 14.dp, p.accent) }
                    Txt(tip, 13f, p.ink, weight = 600)
                }
            }
        }
    }
}

@Composable
private fun Illustration(page: OnboardPage) {
    val p = LocalPalette.current
    Box(
        Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(p.soft, Color.White), start = Offset(0f, 0f), end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)))
            .border(1.dp, p.line, RoundedCornerShape(28.dp)),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(190.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.07f)))
        Box(Modifier.size(136.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.10f)))
        val card = RoundedCornerShape(28.dp)
        Box(
            Modifier.size(104.dp)
                .shadow(16.dp, card, ambientColor = p.accent.copy(alpha = 0.3f), spotColor = p.accent.copy(alpha = 0.3f))
                .background(Brush.linearGradient(listOf(p.g1, p.g3), start = Offset(0f, 0f), end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)), card),
            contentAlignment = Alignment.Center
        ) { Ic(page.icon, 50.dp, Color.White) }
        FloatingBadge(page.badgeA, Modifier.align(Alignment.TopEnd).padding(top = 34.dp, end = 44.dp))
        FloatingBadge(page.badgeB, Modifier.align(Alignment.BottomStart).padding(bottom = 36.dp, start = 44.dp))
    }
}

@Composable
private fun FloatingBadge(icon: String, modifier: Modifier) {
    val p = LocalPalette.current
    Box(
        modifier.size(46.dp).shadow(8.dp, CircleShape, ambientColor = p.accent.copy(alpha = 0.2f), spotColor = p.accent.copy(alpha = 0.2f))
            .background(Color.White, CircleShape).border(1.dp, p.line, CircleShape),
        contentAlignment = Alignment.Center
    ) { Ic(icon, 22.dp, p.accent) }
}
