package com.appstudio.app

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject

/**
 * Holds the signed-in session (JWT access token + rotating refresh token) in encrypted storage.
 * NOTE: the real protection lives on the server. Every backend endpoint verifies the JWT signature,
 * so editing this app can never give access without a valid token issued by the backend.
 */
object Auth {
    private var prefs: SharedPreferences? = null
    private val lock = Any()

    /** Fired when the server rejects the refresh token (session ended / revoked). */
    @Volatile var onSessionExpired: (() -> Unit)? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = try {
            val key = MasterKey.Builder(context.applicationContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                context.applicationContext, "apkcompiler_auth", key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // Never fall back to plaintext token storage. A failed Keystore setup
            // leaves the app signed out and prevents saving a session insecurely.
            context.applicationContext.deleteSharedPreferences("apkcompiler_auth")
            null
        }
    }

    val accessToken: String? get() = prefs?.getString("access", null)
    val refreshToken: String? get() = prefs?.getString("refresh", null)
    val userName: String? get() = prefs?.getString("name", null)
    val userEmail: String? get() = prefs?.getString("email", null)
    val isLoggedIn: Boolean get() = !refreshToken.isNullOrEmpty()

    fun save(access: String, refresh: String, name: String?, email: String?) {
        val store = prefs ?: throw IllegalStateException("Secure sign-in storage is unavailable on this device. Please update Android and try again.")
        store.edit().putString("access", access).putString("refresh", refresh)
            .apply { if (name != null) putString("name", name); if (email != null) putString("email", email) }
            .apply()
    }

    fun clear() { prefs?.edit()?.clear()?.apply() }

    /** exp claim of the JWT in milliseconds (0 when unreadable). Only used to refresh early, never to trust the token. */
    private fun expiresAtMs(token: String): Long = try {
        val payload = token.split(".")[1]
        val json = String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP))
        JSONObject(json).optLong("exp", 0L) * 1000
    } catch (_: Exception) { 0L }

    /** A usable access token, refreshing it first when it is about to expire. Blocking. */
    fun validAccessToken(): String? {
        val token = accessToken
        if (token != null && expiresAtMs(token) - System.currentTimeMillis() > 60_000) return token
        return if (refreshBlocking()) accessToken else null
    }

    /** Exchanges the refresh token for a new pair. Returns false on failure; clears the session if the server rejects it. */
    fun refreshBlocking(): Boolean = synchronized(lock) {
        val rt = refreshToken ?: return false
        try {
            val (code, o) = Api.rawPost("/api/auth/refresh", JSONObject().put("refreshToken", rt))
            when {
                code in 200..299 && o.optString("accessToken").isNotBlank() && o.optString("refreshToken").isNotBlank() -> {
                    save(o.optString("accessToken"), o.optString("refreshToken"), null, null)
                    true
                }
                code == 401 || code == 403 -> { clear(); onSessionExpired?.invoke(); false }
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }
}
