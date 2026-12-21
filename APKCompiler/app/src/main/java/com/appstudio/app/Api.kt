package com.appstudio.app

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class ApiException(message: String, val code: Int = 0) : Exception(message)

data class Sign(val uploadUrl: String, val pathname: String)
data class AuthResult(val accessToken: String, val refreshToken: String, val name: String, val email: String)

object Api {
    private val base: String get() = BuildConfig.BASE_URL.trimEnd('/')
    const val NETWORK_ERROR = "Check your internet connection & try again"

    /** Single HTTP round trip. Never throws for HTTP error codes, only for network failures. */
    private fun rawRequest(path: String, method: String, json: JSONObject?, token: String?): Pair<Int, JSONObject> {
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 20000
            c.readTimeout = 30000
            c.useCaches = false
            c.setRequestProperty("Accept", "application/json")
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            if (json != null) {
                c.doOutput = true
                c.setRequestProperty("content-type", "application/json")
                c.outputStream.use { it.write(json.toString().toByteArray()) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val obj = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
            return code to obj
        } catch (e: IOException) {
            throw ApiException(NETWORK_ERROR)
        } finally {
            c.disconnect()
        }
    }

    /** Used by [Auth] for the refresh call (no bearer token). */
    fun rawPost(path: String, json: JSONObject): Pair<Int, JSONObject> = rawRequest(path, "POST", json, null)

    /** Authenticated call. Adds the JWT, refreshes it when expired, retries once on 401. */
    private fun call(path: String, method: String = "GET", json: JSONObject? = null): JSONObject {
        var retried = false
        while (true) {
            val token = Auth.validAccessToken()
                ?: if (Auth.isLoggedIn) throw ApiException(NETWORK_ERROR)
                else throw ApiException("Your session expired. Please sign in again.", 401)
            val (code, obj) = rawRequest(path, method, json, token)
            if (code in 200..299) return obj
            if (code == 401) {
                if (!retried && Auth.refreshBlocking()) { retried = true; continue }
                if (!Auth.isLoggedIn) throw ApiException("Your session expired. Please sign in again.", 401)
                throw ApiException(NETWORK_ERROR)
            }
            throw ApiException(obj.optString("error").ifBlank { "Request failed ($code)" }, code)
        }
    }

    // ───────── auth ─────────
    private fun parseAuth(o: JSONObject): AuthResult {
        val user = o.optJSONObject("user") ?: JSONObject()
        val access = o.optString("accessToken")
        val refresh = o.optString("refreshToken")
        if (access.isBlank() || refresh.isBlank()) throw ApiException("The server returned an invalid response.")
        return AuthResult(access, refresh, user.optString("name"), user.optString("email"))
    }

    private fun authError(code: Int, o: JSONObject): ApiException {
        val msg = o.optString("error")
        return ApiException(
            msg.ifBlank {
                when (code) {
                    400, 422 -> "Please check the details you entered."
                    401 -> "Incorrect email or password."
                    409 -> "An account with this email already exists."
                    429 -> "Too many attempts. Please try again later."
                    else -> "Something went wrong ($code). Please try again."
                }
            }, code
        )
    }

    suspend fun login(email: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        val (code, o) = rawPost("/api/auth/login", JSONObject().put("email", email).put("password", password))
        if (code !in 200..299) throw authError(code, o)
        parseAuth(o)
    }

    suspend fun register(name: String, email: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        val (code, o) = rawPost("/api/auth/register", JSONObject().put("name", name).put("email", email).put("password", password))
        if (code !in 200..299) throw authError(code, o)
        parseAuth(o)
    }

    suspend fun logout(refreshToken: String?) = withContext(Dispatchers.IO) {
        if (refreshToken.isNullOrBlank()) return@withContext
        try { rawPost("/api/auth/logout", JSONObject().put("refreshToken", refreshToken)) } catch (_: Exception) { }
    }

    // ───────── builds ─────────
    suspend fun builds(): List<BuildItem> = withContext(Dispatchers.IO) {
        val arr = call("/api/builds").optJSONArray("builds") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val art = o.optJSONObject("artifacts") ?: JSONObject()
            val files = mutableListOf<String>()
            val sizes = mutableMapOf<String, Long>()
            art.keys().forEach { k ->
                if (k == "apk" || k == "aab") {
                    files.add(k)
                    sizes[k] = art.optJSONObject(k)?.optLong("size", 0L) ?: 0L
                }
            }
            fun clean(v: String) = v.takeIf { it.isNotBlank() && it != "null" }
            BuildItem(
                id = o.optString("id"),
                state = o.optString("state", "queued"),
                outputKind = o.optString("output_kind"),
                files = files,
                sizes = sizes,
                appName = clean(art.optString("appName")),
                iconAvailable = art.optJSONObject("appIcon") != null,
                createdAt = o.optString("created_at"),
                error = clean(o.optString("error")).orEmpty()
            )
        }
    }

    suspend fun deleteBuild(id: String) = withContext(Dispatchers.IO) {
        call("/api/builds?id=" + URLEncoder.encode(id, "UTF-8"), "DELETE")
    }

    suspend fun fetchAppIcon(id: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val token = Auth.validAccessToken() ?: return@withContext null
            val c = URL(base + "/api/icon?id=" + URLEncoder.encode(id, "UTF-8")).openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.setRequestProperty("Accept", "image/*")
            c.setRequestProperty("Authorization", "Bearer $token")
            if (c.responseCode !in 200..299) { c.disconnect(); return@withContext null }
            val bytes = c.inputStream.use { it.readBytes() }
            c.disconnect()
            bytes.takeIf { it.isNotEmpty() && it.size <= 60000 }
        } catch (_: Exception) { null }
    }

    suspend fun status(id: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val o = call("/api/status?id=" + URLEncoder.encode(id, "UTF-8"))
        o.optString("state") to o.optString("error")
    }

    suspend fun uploadUrl(filename: String): Sign = withContext(Dispatchers.IO) {
        val o = call("/api/upload-url", "POST", JSONObject().put("filename", filename))
        val url = o.optString("uploadUrl")
        if (url.isBlank()) throw ApiException("Could not prepare secure upload.")
        Sign(url, o.optString("pathname"))
    }

    suspend fun startBuild(pathname: String, output: String): String = withContext(Dispatchers.IO) {
        val o = call("/api/build", "POST", JSONObject().put("pathname", pathname).put("output", output))
        val id = o.optString("jobId")
        if (id.isBlank()) throw ApiException("Could not start build.")
        id
    }

    /** PUT to the pre-signed storage URL (the signature authorises it, no bearer token). */
    suspend fun upload(
        cr: ContentResolver, uri: Uri, size: Long, uploadUrl: String, onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val c = URL(uploadUrl).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "PUT"
            c.doOutput = true
            c.connectTimeout = 20000
            c.readTimeout = 60000
            c.setRequestProperty("Content-Type", "application/zip")
            if (size > 0) c.setFixedLengthStreamingMode(size) else c.setChunkedStreamingMode(0)
            val input = cr.openInputStream(uri) ?: throw ApiException("Could not read the selected file.")
            input.use { ins ->
                c.outputStream.use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    var last = -1
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                        if (size > 0) {
                            val pc = (total * 100 / size).toInt()
                            if (pc != last) { last = pc; onProgress(pc / 100f) }
                        }
                    }
                }
            }
            val code = c.responseCode
            if (code !in 200..299) {
                throw ApiException("Object Storage upload failed ($code). $NETWORK_ERROR")
            }
        } catch (e: IOException) {
            throw ApiException(NETWORK_ERROR)
        } finally {
            c.disconnect()
        }
    }

    fun downloadUrl(id: String, file: String): String =
        base + "/api/download?id=" + URLEncoder.encode(id, "UTF-8") + "&file=" + URLEncoder.encode(file, "UTF-8")
}
