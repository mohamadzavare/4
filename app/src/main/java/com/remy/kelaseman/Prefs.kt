package com.remy.kelaseman

import android.content.Context
import android.content.SharedPreferences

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

    /** آدرس سرور کلاسِ من — حتماً باید آدرس سرور مستقرشده‌ی خودت باشد. */
    var serverUrl: String
        get() = sp.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
        set(v) { sp.edit().putString(KEY_SERVER_URL, v.trim().trimEnd('/')).apply() }

    fun clearAuth() {
        sp.edit().remove(KEY_TOKEN).remove(KEY_USERNAME).remove(KEY_DISPLAY_NAME).apply()
    }

    companion object {
        private const val KEY_TOKEN = "token"
        private const val KEY_USERNAME = "username"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_SERVER_URL = "server_url"

        /** مقدار پیش‌فرض — جای نگه‌دارنده؛ کاربر باید آدرس سرور خودش را بگذارد. */
        const val DEFAULT_SERVER_URL = "https://kelasa-man.go.altare.global"
    }
}
