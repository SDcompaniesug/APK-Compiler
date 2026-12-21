package com.appstudio.app.ui

import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appstudio.app.AppViewModel

@Composable
fun LoginScreen(vm: AppViewModel) {
    val p = LocalPalette.current
    val focus = LocalFocusManager.current
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf("") }

    fun submit() {
        if (vm.authBusy) return
        val mail = email.trim().lowercase()
        localError = when {
            register && name.trim().length < 2 -> "Enter your full name."
            !Patterns.EMAIL_ADDRESS.matcher(mail).matches() -> "Enter a valid email address."
            password.length < 8 -> "Password must be at least 8 characters."
            register && password != confirm -> "Passwords do not match."
            else -> ""
        }
        if (localError.isNotEmpty()) return
        focus.clearFocus()
        vm.authError = ""
        if (register) vm.signUp(name.trim(), mail, password) else vm.signIn(mail, password)
    }

    fun switchMode(toRegister: Boolean) {
        register = toRegister
        localError = ""
        vm.authError = ""
        password = ""
        confirm = ""
    }

    val error = localError.ifEmpty { vm.authError }

    Column(Modifier.fillMaxSize().background(p.bg).verticalScroll(rememberScrollState()).imePadding()) {
        // ───── header ─────
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                .background(Brush.linearGradient(listOf(p.g1, p.g2, p.g3), start = Offset(0f, 0f), end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)))
                .statusBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 30.dp, bottom = 72.dp)
        ) {
            Column {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                    Ic("box", 30.dp, p.accent)
                }
                Txt("APK Compiler", 26f, Color.White, Modifier.padding(top = 18.dp), 800, ls = -0.02f)
                Txt(
                    "Sign in to build, track and download your Android apps.", 13.5f,
                    Color.White.copy(alpha = 0.85f), Modifier.padding(top = 6.dp), lh = 1.5f
                )
            }
        }

        Column(Modifier.offset(y = (-40).dp).padding(horizontal = 18.dp)) {
            Column(Modifier.fillMaxWidth().card(p, 20.dp).padding(20.dp)) {
                // segmented switch
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.soft).padding(4.dp)) {
                    listOf(false to "Sign in", true to "Create account").forEach { (isRegister, label) ->
                        val sel = register == isRegister
                        Box(
                            Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(9.dp))
                                .background(if (sel) p.accent else Color.Transparent)
                                .clickable { switchMode(isRegister) },
                            contentAlignment = Alignment.Center
                        ) { Txt(label, 13f, if (sel) Color.White else p.muted, weight = 700) }
                    }
                }

                Txt(if (register) "Create your account" else "Welcome back", 21f, p.ink, Modifier.padding(top = 22.dp), 800, ls = -0.02f)
                Txt(
                    if (register) "Join to start compiling Android projects in the cloud." else "Sign in to continue to your builds.",
                    13f, p.muted, Modifier.padding(top = 4.dp, bottom = 20.dp), lh = 1.45f
                )

                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (register) {
                        AuthField(
                            "Full name", name, { name = it }, "user", "Your name",
                            KeyboardType.Text, ImeAction.Next, capitalization = KeyboardCapitalization.Words
                        )
                    }
                    AuthField("Email", email, { email = it }, "mail", "you@example.com", KeyboardType.Email, ImeAction.Next)
                    AuthField(
                        "Password", password, { password = it }, "lock",
                        if (register) "At least 8 characters" else "Your password",
                        KeyboardType.Password, if (register) ImeAction.Next else ImeAction.Done,
                        onDone = { submit() }, password = true, visible = showPassword, onToggle = { showPassword = !showPassword }
                    )
                    if (register) {
                        AuthField(
                            "Confirm password", confirm, { confirm = it }, "lock", "Repeat your password",
                            KeyboardType.Password, ImeAction.Done, onDone = { submit() },
                            password = true, visible = showPassword, onToggle = { showPassword = !showPassword }
                        )
                    }
                }

                if (error.isNotEmpty()) {
                    val eShape = RoundedCornerShape(10.dp)
                    Row(
                        Modifier.padding(top = 16.dp).fillMaxWidth().clip(eShape)
                            .background(Ui.danger.copy(alpha = 0.08f)).border(1.dp, Ui.danger.copy(alpha = 0.25f), eShape).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top
                    ) {
                        Ic("info", 18.dp, Ui.danger)
                        Txt(error, 12.5f, Ui.danger, Modifier.weight(1f), 600, lh = 1.4f)
                    }
                }

                val bShape = RoundedCornerShape(10.dp)
                Row(
                    Modifier.padding(top = 20.dp).fillMaxWidth()
                        .alpha(if (vm.authBusy) 0.8f else 1f)
                        .shadow(10.dp, bShape, ambientColor = p.accent.copy(alpha = 0.28f), spotColor = p.accent.copy(alpha = 0.28f))
                        .background(p.accent, bShape).clip(bShape)
                        .clickable(enabled = !vm.authBusy) { submit() }.padding(15.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (vm.authBusy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    Txt(
                        if (vm.authBusy) "Please wait…" else if (register) "Create account" else "Sign in",
                        15f, Color.White, weight = 700
                    )
                }

                Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Txt(if (register) "Already have an account? " else "New here? ", 13f, p.muted)
                    Txt(
                        if (register) "Sign in" else "Create account", 13f, p.accent,
                        Modifier.clickable { switchMode(!register) }.padding(vertical = 4.dp), 800
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 28.dp).navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically
            ) {
                Ic("lock", 14.dp, p.muted)
                Txt("Secured with token-based authentication", 11.5f, p.muted, align = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun AuthField(
    label: String, value: String, onChange: (String) -> Unit, icon: String, placeholder: String,
    keyboardType: KeyboardType, imeAction: ImeAction, onDone: () -> Unit = {},
    password: Boolean = false, visible: Boolean = false, onToggle: (() -> Unit)? = null,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None
) {
    val p = LocalPalette.current
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Column {
        Txt(label, 12f, p.ink, Modifier.padding(bottom = 6.dp), 700)
        Row(
            Modifier.fillMaxWidth().height(50.dp).clip(shape)
                .background(if (focused) Color.White else p.bg)
                .border(if (focused) 1.5.dp else 1.dp, if (focused) p.accent else p.line2, shape)
                .padding(start = 14.dp, end = if (onToggle != null) 8.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Ic(icon, 19.dp, if (focused) p.accent else p.muted)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Txt(placeholder, 14f, p.muted.copy(alpha = 0.7f), maxLines = 1)
                BasicTextField(
                    value = value, onValueChange = onChange, singleLine = true,
                    textStyle = TextStyle(fontSize = 14.sp, color = p.ink, fontFamily = AppFont, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(p.accent),
                    visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction, capitalization = capitalization, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }, onDone = { onDone() }),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                )
            }
            if (onToggle != null) {
                Box(Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onToggle), contentAlignment = Alignment.Center) {
                    Ic(if (visible) "eye_off" else "eye", 19.dp, p.muted)
                }
            }
        }
    }
}
