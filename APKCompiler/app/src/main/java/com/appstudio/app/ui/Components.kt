package com.appstudio.app.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.appstudio.app.*

@Composable
fun Txt(
    text: String, size: Float, color: Color, modifier: Modifier = Modifier,
    weight: Int = 500, lh: Float? = null, ls: Float = 0f,
    maxLines: Int = Int.MAX_VALUE, align: TextAlign? = null
) {
    Text(
        text = text, modifier = modifier, color = color,
        fontSize = size.sp, fontWeight = FontWeight(weight), fontFamily = AppFont,
        lineHeight = if (lh != null) (size * lh).sp else TextUnit.Unspecified,
        letterSpacing = ls.em, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align
    )
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier, color: Color? = null) {
    val p = LocalPalette.current
    Txt(text, 12f, color ?: p.muted, modifier, lh = 1.45f)
}

@Composable
fun Sec(text: String) {
    val p = LocalPalette.current
    Txt(text, 17f, p.ink, Modifier.padding(top = 26.dp, bottom = 12.dp), 800, ls = -0.01f)
}

@Composable
fun LinkBtn(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    Txt(
        text, 13.5f, p.accent,
        Modifier.alpha(if (enabled) 1f else 0.4f).clickable(enabled = enabled, onClick = onClick).padding(vertical = 6.dp),
        700
    )
}

fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 1.5.dp, dash: Dp = 6.dp, gap: Dp = 4.dp) =
    this.drawBehind {
        val sw = width.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(sw / 2, sw / 2),
            size = Size(size.width - sw, size.height - sw),
            cornerRadius = CornerRadius(radius.toPx()),
            style = Stroke(width = sw, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx(), gap.toPx())))
        )
    }

@Composable
fun IconBtn(icon: String, desc: String, badge: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    val s = RoundedCornerShape(8.dp)
    Box(
        Modifier.size(42.dp).clip(s).background(Ui.surface).border(1.dp, p.line, s).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Ic(icon, 20.dp, p.ink)
        if (badge) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 10.dp).size(10.dp)
                    .clip(CircleShape).background(Ui.badge).border(2.dp, Ui.surface, CircleShape)
            )
        }
    }
}

@Composable
fun BuildAvatar(name: String, size: Dp, radius: Dp, fontSize: Float, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(radius)).background(colorFor(name)),
        contentAlignment = Alignment.Center
    ) { Txt(initials(name), fontSize, Color.White, weight = 800) }
}

@Composable
fun StatusLabel(state: String, size: Float = 11f) {
    val p = LocalPalette.current
    val c = when (state) {
        "complete" -> Ui.ok
        "failed" -> Ui.danger
        "queued" -> Ui.warn
        else -> p.accent
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(c))
        Txt(stateText(state), size, c, weight = 700)
    }
}

@Composable
fun DlButton(size: Dp, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val s = RoundedCornerShape(8.dp)
    Box(
        Modifier.size(size).clip(s).background(Ui.surface).border(1.dp, p.line2, s)
            .alpha(if (enabled) 1f else 0.4f).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Ic("download", if (size >= 40.dp) 19.dp else 18.dp, if (enabled) p.accent else p.muted) }
}

@Composable
fun PrimaryButton(text: String, icon: String, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    val s = RoundedCornerShape(8.dp)
    Row(
        Modifier.padding(top = 14.dp).fillMaxWidth()
            .alpha(if (enabled) 1f else 0.75f)
            .shadow(10.dp, s, ambientColor = p.accent.copy(alpha = 0.28f), spotColor = p.accent.copy(alpha = 0.28f))
            .background(p.accent, s).clip(s)
            .clickable(enabled = enabled, onClick = onClick).padding(15.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Ic(icon, 20.dp, Color.White)
        Txt(text, 15f, Color.White, weight = 700)
    }
}

@Composable
fun IconChip(icon: String, size: Dp = 38.dp, iconSize: Dp = 20.dp) {
    val p = LocalPalette.current
    Box(Modifier.size(size).clip(RoundedCornerShape(9.dp)).background(p.soft), contentAlignment = Alignment.Center) {
        Ic(icon, iconSize, p.accent)
    }
}

@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().card(p), content = content)
}

@Composable
fun Divider1() {
    val p = LocalPalette.current
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
}

@Composable
fun SettingRow(icon: String, title: String, sub: String, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        IconChip(icon)
        Column(Modifier.weight(1f)) {
            Txt(title, 14f, p.ink, weight = 700)
            Txt(sub, 12f, p.muted)
        }
        trailing()
    }
}

@Composable
fun InfoRow(a: String, b: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(a, 15f, p.ink, Modifier.weight(1f), 800)
        Txt(b, 14f, p.muted, weight = 600)
    }
}

@Composable
fun AppSwitch(checked: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    val off by animateDpAsState(if (checked) 18.dp else 0.dp, label = "sw")
    Box(
        Modifier.size(46.dp, 28.dp).clip(CircleShape).background(if (checked) p.accent else p.line2)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
    ) {
        Box(Modifier.offset(x = 3.dp + off, y = 3.dp).size(22.dp).shadow(2.dp, CircleShape).background(Color.White, CircleShape))
    }
}

@Composable
fun AppSelect(value: String, options: List<String>, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    val s = RoundedCornerShape(8.dp)
    Box {
        Row(
            Modifier.clip(s).background(Ui.surface).border(1.dp, p.line2, s).clickable { open = true }
                .padding(start = 12.dp, top = 9.dp, bottom = 9.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Txt(value, 14f, p.ink)
            Ic("chev", 14.dp, p.muted, Modifier.rotate(90f))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Ui.surface) {
            options.forEach {
                DropdownMenuItem(text = { Txt(it, 14f, p.ink) }, onClick = { open = false; onChange(it) })
            }
        }
    }
}
