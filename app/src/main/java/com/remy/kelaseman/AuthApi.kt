package com.remy.kelaseman

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AuthUser(val token: String, val username: String, val displayName: String, val avatarUrl: String? = null)
data class MeUser(val username: String, val displayName: String, val avatarUrl: String? = null)

/** تکلیف یک کلاس — deadline بر حسب میلی‌ثانیه‌ی epoch، یا null یعنی بدون مهلت. */
data class Assignment(
    val id: String,
    val code: String,
    val title: String,
    val description: String,
    val deadline: Long?,
    val createdBy: String,
    val createdAt: Long,
)

/** ارسال یک تکلیف توسط یک دانش‌آموز. */
data class Submission(
    val assignmentId: String,
    val username: String,
    val displayName: String,
    val text: String,
    val fileName: String?,
    val submittedAt: Long,
    val done: Boolean,
)

/** کلاس زمان‌بندی‌شده — startsAt بر حسب میلی‌ثانیه‌ی epoch. */
data class ScheduledClass(
    val id: String,
    val code: String?,
    val title: String,
    val startsAt: Long,
    val createdBy: String,
)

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

    private fun getPublic(path: String): JSONObject {
        val request = Request.Builder().url(base + path).build()
        return execute(request)
    }

    private fun delete(path: String, token: String): JSONObject {
        val request = Request.Builder()
            .url(base + path)
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        return execute(request)
    }

    /** بایت‌های خام یک GET (مثلاً عکس آواتار) — روی خطا null برمی‌گردد، نه استثنا. */
    fun getBytes(path: String, token: String? = null): ByteArray? {
        val builder = Request.Builder().url(base + path)
        if (token != null) builder.header("Authorization", "Bearer $token")
        return try {
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.bytes()
            }
        } catch (e: Exception) {
            null
        }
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
            avatarUrl = json.optString("avatarUrl").takeIf { it.isNotEmpty() },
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
            avatarUrl = json.optString("avatarUrl").takeIf { it.isNotEmpty() },
        )
    }

    /** بررسی نشست: GET /api/auth/me */
    fun me(token: String): MeUser {
        val json = get("/api/auth/me", token)
        return MeUser(
            username = json.getString("username"),
            displayName = json.getString("displayName"),
            avatarUrl = json.optString("avatarUrl").takeIf { it.isNotEmpty() },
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
            avatarUrl = json.optString("avatarUrl").takeIf { it.isNotEmpty() },
        )
    }

    // ---------- آواتار ----------

    /** آپلود عکس پروفایل: POST /api/auth/avatar — برمی‌گرداند avatarUrl سرور. */
    fun uploadAvatar(token: String, dataUrl: String): String {
        val body = JSONObject().apply { put("image", dataUrl) }
        val request = Request.Builder()
            .url(base + "/api/auth/avatar")
            .header("Authorization", "Bearer $token")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return execute(request).getString("avatarUrl")
    }

    /** حذف عکس پروفایل از سرور: DELETE /api/auth/avatar */
    fun deleteAvatar(token: String) {
        delete("/api/auth/avatar", token)
    }

    /** دانلود عکس یک کاربر: GET /api/avatar/<username> — اگر عکسی نیست null. */
    fun fetchAvatarBytes(username: String): ByteArray? = getBytes("/api/avatar/$username")

    // ---------- تکالیف ----------

    private fun assignmentFromJson(o: JSONObject) = Assignment(
        id = o.optString("id"),
        code = o.optString("code"),
        title = o.optString("title"),
        description = o.optString("description"),
        deadline = if (o.isNull("deadline")) null else o.optLong("deadline"),
        createdBy = o.optString("createdBy"),
        createdAt = o.optLong("createdAt"),
    )

    private fun submissionFromJson(o: JSONObject) = Submission(
        assignmentId = o.optString("assignmentId"),
        username = o.optString("username"),
        displayName = o.optString("displayName"),
        text = o.optString("text"),
        fileName = if (o.isNull("fileName")) null else o.optString("fileName").takeIf { it.isNotEmpty() },
        submittedAt = o.optLong("submittedAt"),
        done = o.optBoolean("done"),
    )

    /** ساختن تکلیف: POST /api/assignments (فقط سازنده‌ی کلاس) */
    fun createAssignment(token: String, code: String, title: String, description: String, deadline: Long?): Assignment {
        val body = JSONObject().apply {
            put("code", code)
            put("title", title)
            put("description", description)
            if (deadline != null) put("deadline", deadline) else put("deadline", JSONObject.NULL)
        }
        val request = Request.Builder()
            .url(base + "/api/assignments")
            .header("Authorization", "Bearer $token")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return assignmentFromJson(execute(request).getJSONObject("assignment"))
    }

    /** لیست تکالیف یک کلاس: GET /api/assignments?code=XXXX */
    fun listAssignments(code: String): List<Assignment> {
        val json = getPublic("/api/assignments?code=" + java.net.URLEncoder.encode(code, "UTF-8"))
        val out = mutableListOf<Assignment>()
        val arr = json.optJSONArray("assignments")
        if (arr != null) for (i in 0 until arr.length()) out.add(assignmentFromJson(arr.getJSONObject(i)))
        return out
    }

    /** ارسال تکلیف: POST /api/assignments/:id/submit — متن یا فایل (base64) لازم است. */
    fun submitAssignment(
        token: String,
        assignmentId: String,
        text: String?,
        fileName: String?,
        fileDataBase64: String?,
        mime: String?,
    ): Submission {
        val body = JSONObject().apply {
            if (text != null) put("text", text)
            if (fileName != null) put("fileName", fileName)
            if (fileDataBase64 != null) put("fileData", fileDataBase64)
            if (mime != null) put("mime", mime)
        }
        val request = Request.Builder()
            .url(base + "/api/assignments/$assignmentId/submit")
            .header("Authorization", "Bearer $token")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return submissionFromJson(execute(request).getJSONObject("submission"))
    }

    /** ارسال‌های یک تکلیف: GET /api/assignments/:id/submissions (فقط سازنده) */
    fun listSubmissions(token: String, assignmentId: String): List<Submission> {
        val json = get("/api/assignments/$assignmentId/submissions", token)
        val out = mutableListOf<Submission>()
        val arr = json.optJSONArray("submissions")
        if (arr != null) for (i in 0 until arr.length()) out.add(submissionFromJson(arr.getJSONObject(i)))
        return out
    }

    /** تیک «انجام شد» برای یک ارسال: POST /api/assignments/:id/submissions/:username/done */
    fun markSubmissionDone(token: String, assignmentId: String, username: String, done: Boolean): Submission {
        val body = JSONObject().apply { put("done", done) }
        val request = Request.Builder()
            .url(base + "/api/assignments/$assignmentId/submissions/$username/done")
            .header("Authorization", "Bearer $token")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return submissionFromJson(execute(request).getJSONObject("submission"))
    }

    // ---------- کلاس‌های زمان‌بندی‌شده ----------

    private fun scheduledFromJson(o: JSONObject) = ScheduledClass(
        id = o.optString("id"),
        code = if (o.isNull("code")) null else o.optString("code").takeIf { it.isNotEmpty() },
        title = o.optString("title"),
        startsAt = o.optLong("startsAt"),
        createdBy = o.optString("createdBy"),
    )

    /** زمان‌بندی کلاس جدید: POST /api/classes/schedule */
    fun scheduleClass(token: String, code: String?, title: String, startsAt: Long): ScheduledClass {
        val body = JSONObject().apply {
            if (code != null) put("code", code)
            put("title", title)
            put("startsAt", startsAt)
        }
        val request = Request.Builder()
            .url(base + "/api/classes/schedule")
            .header("Authorization", "Bearer $token")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return scheduledFromJson(execute(request).getJSONObject("scheduled"))
    }

    /** لیست کلاس‌های زمان‌بندی‌شده: GET /api/classes/scheduled */
    fun listScheduled(): List<ScheduledClass> {
        val json = getPublic("/api/classes/scheduled")
        val out = mutableListOf<ScheduledClass>()
        val arr = json.optJSONArray("classes")
        if (arr != null) for (i in 0 until arr.length()) out.add(scheduledFromJson(arr.getJSONObject(i)))
        return out
    }

    /** لغو یک کلاس زمان‌بندی‌شده: DELETE /api/classes/schedule/:id */
    fun cancelScheduled(token: String, id: String) {
        delete("/api/classes/schedule/$id", token)
    }
}
