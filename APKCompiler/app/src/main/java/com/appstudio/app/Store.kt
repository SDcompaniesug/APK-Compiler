package com.appstudio.app

import android.content.Context
import org.json.JSONObject

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("apkcompiler_cobalt_prefs_v1", Context.MODE_PRIVATE)

    var theme: String
        get() = sp.getString("theme", "blue") ?: "blue"
        set(v) { sp.edit().putString("theme", v).apply() }

    var output: String
        get() = sp.getString("output", "apk") ?: "apk"
        set(v) { sp.edit().putString("output", v).apply() }

    var notifications: Boolean
        get() = sp.getBoolean("notifications", true)
        set(v) { sp.edit().putBoolean("notifications", v).apply() }

    var format: String
        get() = sp.getString("format", "APK") ?: "APK"
        set(v) { sp.edit().putString("format", v).apply() }

    var type: String
        get() = sp.getString("type", "Debug") ?: "Debug"
        set(v) { sp.edit().putString("type", v).apply() }

    var remember: Boolean
        get() = sp.getBoolean("remember", true)
        set(v) { sp.edit().putBoolean("remember", v).apply() }

    var welcomeSeen: Boolean
        get() = sp.getBoolean("welcome_seen", false)
        set(v) { sp.edit().putBoolean("welcome_seen", v).apply() }

    var firstRunDone: Boolean
        get() = sp.getBoolean("first_run_done", false)
        set(v) { sp.edit().putBoolean("first_run_done", v).apply() }

    var labels: Map<String, String>
        get() {
            val o = try { JSONObject(sp.getString("labels", "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
            return o.keys().asSequence().associateWith { o.optString(it) }
        }
        set(v) {
            val o = JSONObject()
            v.forEach { (k, s) -> o.put(k, s) }
            sp.edit().putString("labels", o.toString()).apply()
        }
}
