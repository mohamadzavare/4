package com.remy.kelaseman

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AuthUser(val token: String, val username: String, val displayName: String)
data class MeUser(val username: String, val displayName: String)

class AuthException(message: String) : Exception(message)

/**
 * فراخوانی API احراز هویت سرور کلاسِ من با OkHttp.
 * پیام خطای سرور (فیلد error در JSON) مستقیم به کاربر نشان داده می‌شود.
 */
class AuthApi(baseUrl: String) {
    private val base = baseUrl.trimEnd('/')
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun post(path: String, body: JSONObject): JSONObject {
        val request = Request.Builder()
            .url(base + path)
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return execute(request)
    }

    private fun get(path: String, token: String): JSONObject {
        val request = Request.Builder()
            .url(base + path)
            .header("Authorization", "Bearer $token")
            .build()
        return execute(request)
    }

    private fun execute(request: Request): JSONObject {
        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string() ?: ""
            val json = try {
                JSONObject(text)
            } catch (e: Exception) {
                JSONObject()
            }
            if (!resp.isSuccessful) {
                throw AuthException(json.optString("error", "خطای سرور (${resp.code})"))
            }
            return json
        }
    }

    /** ثبت‌نام: POST /api/auth/register */
    fun register(username: String, password: String, displayName: String): AuthUser {
        val json = post(
            "/api/auth/register",
            JSONObject().apply {
                put("username", username)
                put("password", password)
                put("displayName", displayName)
            },
        )
        return AuthUser(
            token = json.getString("token"),
            username = json.getString("username"),
            displayName = json.getString("displayName"),
        )
    }

    /** ورود: POST /api/auth/login */
    fun login(username: String, password: String): AuthUser {
        val json = post(
            "/api/auth/login",
            JSONObject().apply {
                put("username", username)
                put("password", password)
            },
        )
        return AuthUser(
            token = json.getString("token"),
            username = json.getString("username"),
            displayName = json.getString("displayName"),
        )
    }

    /** بررسی نشست: GET /api/auth/me */
    fun me(token: String): MeUser {
        val json = get("/api/auth/me", token)
        return MeUser(
            username = json.getString("username"),
            displayName = json.getString("displayName"),
        )
    }

    /** ویرایش پروفایل: POST /api/auth/profile — تغییر نام نمایشی و/یا نام کاربری */
    fun updateProfile(token: String, displayName: String?, newUsername: String?): MeUser {
        val body = JSONObject()
        if (displayName != null) body.put("displayName", displayName)
        if (newUsername != null) body.put("newUsername", newUsername)
        val request = Request.Builder()
            .url(base + "/api/auth/profile")
            .header("Authorization", "Bearer $token")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        val json = execute(request)
        return MeUser(
            username = json.getString("username"),
            displayName = json.getString("displayName"),
        )
    }
}
