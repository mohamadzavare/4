package com.remy.kelaseman

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** یک کلاس که کاربر واردش شده یا ساخته — برای لیست «کلاس‌های من» در خانه. */
data class RecentClass(val code: String, val title: String, val lastJoined: Long)

/**
 * ذخیره‌سازی محلی: توکن نشست، نام کاربر و آدرس سرور.
 * توکن مثل رمز نگه داشته می‌شود؛ فقط همین گوشی به آن دسترسی دارد.
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("kelaseman", Context.MODE_PRIVATE)

    var token: String?
        get() = sp.getString(KEY_TOKEN, null)
        set(v) { sp.edit().putString(KEY_TOKEN, v).apply() }

    var username: String?
        get() = sp.getString(KEY_USERNAME, null)
        set(v) { sp.edit().putString(KEY_USERNAME, v).apply() }

    var displayName: String?
        get() = sp.getString(KEY_DISPLAY_NAME, null)
        set(v) { sp.edit().putString(KEY_DISPLAY_NAME, v).apply() }

    /** آدرس آواتار سرور (null یعنی عکس پروفایل روی سرور ندارد). */
    var avatarUrl: String?
        get() = sp.getString(KEY_AVATAR_URL, null)
        set(v) { sp.edit().putString(KEY_AVATAR_URL, v).apply() }

    /** آدرس سرور کلاسِ من — حتماً باید آدرس سرور مستقرشده‌ی خودت باشد. */
    var serverUrl: String
        get() = sp.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
        set(v) { sp.edit().putString(KEY_SERVER_URL, v.trim().trimEnd('/')).apply() }

    fun clearAuth() {
        sp.edit().remove(KEY_TOKEN).remove(KEY_USERNAME).remove(KEY_DISPLAY_NAME).remove(KEY_AVATAR_URL).apply()
    }

    /** کلاس‌های اخیری که واردشان شده — تازه‌ترین اول، حداکثر ۱۰ تا. */
    var recentClasses: List<RecentClass>
        get() {
            val raw = sp.getString(KEY_RECENT_CLASSES, null) ?: return emptyList()
            return try {
                val arr = JSONArray(raw)
                List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    RecentClass(
                        code = o.optString("code"),
                        title = o.optString("title"),
                        lastJoined = o.optLong("lastJoined"),
                    )
                }.filter { it.code.isNotBlank() }
            } catch (e: Exception) {
                emptyList()
            }
        }
        private set(v) {
            val arr = JSONArray()
            v.forEach {
                arr.put(
                    JSONObject().apply {
                        put("code", it.code)
                        put("title", it.title)
                        put("lastJoined", it.lastJoined)
                    },
                )
            }
            sp.edit().putString(KEY_RECENT_CLASSES, arr.toString()).apply()
        }

    fun addRecentClass(code: String, title: String) {
        val cleanCode = code.trim().uppercase()
        if (cleanCode.isBlank()) return
        val list = recentClasses.toMutableList()
        list.removeAll { it.code.equals(cleanCode, ignoreCase = true) }
        list.add(0, RecentClass(cleanCode, title.ifBlank { "کلاس $cleanCode" }, System.currentTimeMillis()))
        recentClasses = list.take(10)
    }

    companion object {
        private const val KEY_TOKEN = "token"
        private const val KEY_USERNAME = "username"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_AVATAR_URL = "avatar_url"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_RECENT_CLASSES = "recent_classes"

        /** مقدار پیش‌فرض — جای نگه‌دارنده؛ کاربر باید آدرس سرور خودش را بگذارد. */
        const val DEFAULT_SERVER_URL = "https://vclass.go.altare.global"
        const val KEY_THEME_MODE = "theme_mode"
    }

    /** تم برنامه: 0 = سیستم، 1 = روشن، 2 = تاریک */
    var themeMode: Int
        get() = sp.getInt(KEY_THEME_MODE, 0)
        set(v) = sp.edit().putInt(KEY_THEME_MODE, v).apply()
}
