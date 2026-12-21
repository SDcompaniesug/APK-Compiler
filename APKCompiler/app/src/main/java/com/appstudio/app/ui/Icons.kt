package com.appstudio.app.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.appstudio.app.R

/** Real vector drawables (res/drawable/ic_ui_*.xml), tinted at draw time. */
private fun iconRes(name: String): Int = when (name) {
    "home" -> R.drawable.ic_ui_home
    "layers" -> R.drawable.ic_ui_layers
    "gear" -> R.drawable.ic_ui_gear
    "sliders" -> R.drawable.ic_ui_sliders
    "download" -> R.drawable.ic_ui_download
    "upload" -> R.drawable.ic_ui_upload
    "file" -> R.drawable.ic_ui_file
    "box" -> R.drawable.ic_ui_box
    "shield" -> R.drawable.ic_ui_shield
    "refresh" -> R.drawable.ic_ui_refresh
    "palette" -> R.drawable.ic_ui_palette
    "tag" -> R.drawable.ic_ui_tag
    "bell" -> R.drawable.ic_ui_bell
    "back" -> R.drawable.ic_ui_back
    "chev" -> R.drawable.ic_ui_chev
    "info" -> R.drawable.ic_ui_info
    "user" -> R.drawable.ic_ui_user
    "doc" -> R.drawable.ic_ui_doc
    "lock" -> R.drawable.ic_ui_lock
    "clock" -> R.drawable.ic_ui_clock
    "ok" -> R.drawable.ic_ui_ok
    "mail" -> R.drawable.ic_ui_mail
    "eye" -> R.drawable.ic_ui_eye
    "eye_off" -> R.drawable.ic_ui_eye_off
    "logout" -> R.drawable.ic_ui_logout
    "cloud_upload" -> R.drawable.ic_mat_cloud_upload
    "android" -> R.drawable.ic_mat_android
    "inventory" -> R.drawable.ic_mat_inventory2
    else -> R.drawable.ic_ui_info
}

@Composable
fun Ic(name: String, size: Dp, tint: Color, modifier: Modifier = Modifier) {
    Icon(painterResource(iconRes(name)), contentDescription = null, tint = tint, modifier = modifier.size(size))
}
