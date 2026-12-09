package com.remy.kelaseman

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.VisualTransformation
import java.io.FileOutputStream
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashHandler(applicationContext)
        val prefs = Prefs(this)
        setContent {
            KelasEManApp(prefs)
        }
    }
}

/**
 * نسخه‌ی نمایشی برنامه — با versionName در app/build.gradle.kts هماهنگ نگه دار.
 * (BuildConfig در اسکریپت بررسی محلی ساخته نمی‌شود، برای همین اینجا ثابت است.)
 */
private const val APP_VERSION_NAME = "1.3.0"

/** تنها ادمین برنامه: فقط mahdi می‌تواند آدرس سرور را عوض کند. */
private const val ADMIN_USERNAME = "mahdi"

/** پالت رنگی برنامه: لایت = مشکی به‌جای بنفش، دارک = نیلی/بنفش. */
private data class AppPalette(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val text: Color,
    val muted: Color,
    val primary: Color,
    val primary2: Color,
    val fieldBg: Color,
    val navBar: Color,
    val indicator: Color,
    val createCardBg: Color,
)

@Composable
private fun rememberPalette(themeMode: Int): AppPalette {
    val dark = when (themeMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    return if (dark) {
        AppPalette(
            isDark = true,
            bg = Color(0xFF0B1220),
            card = Color(0xFF151F32),
            text = Color.White,
            muted = Color(0xFF9CA3AF),
            primary = Color.White,
            primary2 = Color(0xFF9CA3AF),
            fieldBg = Color(0xFF1F2937),
            navBar = Color(0xFF111827),
            indicator = Color(0xFF1E293B),
            createCardBg = Color(0xFF1E293B),
        )
    } else {
        AppPalette(
            isDark = false,
            bg = Color(0xFFF6F7FB),
            card = Color.White,
            text = Color(0xFF111827),
            muted = Color(0xFF6B7280),
            primary = Color(0xFF111827),
            primary2 = Color(0xFF374151),
            fieldBg = Color(0xFFF1F3F9),
            navBar = Color.White,
            indicator = Color(0xFFE5E7EB),
            createCardBg = Color(0xFFF1F3F9),
        )
    }
}

/**
 * اگر برنامه کرش کند، رد خطا را در crash-last.txt ذخیره می‌کند تا دفعه‌ی بعد
 * در صفحه‌ی خانه دیده شود و بشود برای بررسی فرستاد — به‌جای اینکه بی‌صدا بپرد.
 */
private fun installCrashHandler(context: Context) {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        try {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            File(context.filesDir, "crash-last.txt")
                .writeText("$stamp\n$throwable\n$sw")
        } catch (_: Exception) {
            // نادیده
        }
        previous?.uncaughtException(thread, throwable)
    }
}

private sealed interface Screen {
    data object Loading : Screen
    data object Login : Screen
    data object Register : Screen
    data object Home : Screen
    data class InClass(val code: String?) : Screen
}

@Composable
private fun KelasEManApp(prefs: Prefs) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf<Screen>(Screen.Loading) }
    var username by remember { mutableStateOf(prefs.username) }
    var displayName by remember { mutableStateOf(prefs.displayName) }
    var serverUrl by remember { mutableStateOf(prefs.serverUrl) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var themeMode by remember { mutableStateOf(prefs.themeMode) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { /* نتیجه مهم نیست؛ کارت دسترسی داخل اتاق، راه درست را نشان می‌دهد */ }

    // ورود خودکار موقع باز شدن برنامه
    LaunchedEffect(Unit) {
        permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        val token = prefs.token
        if (token.isNullOrBlank()) {
            screen = Screen.Login
            return@LaunchedEffect
        }
        try {
            val me = withContext(Dispatchers.IO) { AuthApi(prefs.serverUrl).me(token) }
            prefs.username = me.username
            prefs.displayName = me.displayName
            prefs.avatarUrl = me.avatarUrl
            username = me.username
            displayName = me.displayName
            // اگر روی سرور عکس هست و روی گوشی نیست، دانلودش کن تا سربرگ عکس نشان دهد.
            if (me.avatarUrl != null && !avatarFile(context).exists()) {
                withContext(Dispatchers.IO) {
                    try {
                        val bytes = AuthApi(prefs.serverUrl).fetchAvatarBytes(me.username)
                        if (bytes != null) avatarFile(context).writeBytes(bytes)
                    } catch (e: Exception) {
                        // نادیده — حرف اول نام نشان داده می‌شود
                    }
                }
            }
            screen = Screen.Home
        } catch (e: Exception) {
            // توکن دیگر معتبر نیست (مثلاً سرور ریست شده) — دوباره وارد شو
            prefs.clearAuth()
            screen = Screen.Login
        }
    }

    fun saveSession(user: AuthUser, server: String) {
        prefs.token = user.token
        prefs.username = user.username
        prefs.displayName = user.displayName
        prefs.avatarUrl = user.avatarUrl
        prefs.serverUrl = server
        username = user.username
        displayName = user.displayName
        screen = Screen.Home
    }

    fun doLogin(user: String, pass: String, server: String) {
        if (user.isBlank() || pass.isBlank()) {
            error = "نام کاربری و رمز عبور را بنویس"
            return
        }
        scope.launch {
            busy = true
            error = null
            try {
                val u = withContext(Dispatchers.IO) { AuthApi(server).login(user.trim(), pass) }
                saveSession(u, server)
            } catch (e: Exception) {
                error = e.message ?: "خطایی رخ داد"
            } finally {
                busy = false
            }
        }
    }

    fun doRegister(user: String, pass: String, name: String, server: String) {
        if (user.isBlank() || pass.isBlank() || name.isBlank()) {
            error = "نام کاربری، رمز عبور و نام نمایشی را بنویس"
            return
        }
        scope.launch {
            busy = true
            error = null
            try {
                val u = withContext(Dispatchers.IO) {
                    AuthApi(server).register(user.trim(), pass, name.trim())
                }
                saveSession(u, server)
            } catch (e: Exception) {
                error = e.message ?: "خطایی رخ داد"
            } finally {
                busy = false
            }
        }
    }

    val palette = rememberPalette(themeMode)
    val isAdmin = username == ADMIN_USERNAME

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val scheme = if (palette.isDark) darkColorScheme(
            primary = Color.White,
            onPrimary = Color(0xFF111827),
            background = Color(0xFF0B1220),
            surface = Color(0xFF111827),
            onBackground = Color.White,
            onSurface = Color.White,
            surfaceVariant = Color(0xFF1F2937),
            onSurfaceVariant = Color(0xFF9CA3AF),
            error = Color(0xFFF87171),
        ) else lightColorScheme(
            primary = Color(0xFF111827),
            onPrimary = Color.White,
            background = Color(0xFFF6F7FB),
            surface = Color.White,
            onBackground = Color(0xFF111827),
            onSurface = Color(0xFF111827),
            surfaceVariant = Color(0xFFF1F3F9),
            onSurfaceVariant = Color(0xFF6B7280),
        )
        MaterialTheme(colorScheme = scheme) {
            Surface(modifier = Modifier.fillMaxSize()) {
                when (val s = screen) {
                    Screen.Loading -> Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("در حال بررسی ورود…")
                    }

                    Screen.Login -> AuthForm(
                        title = "خوش برگشتی",
                        subtitle = "برای ادامه وارد حسابت شو",
                        submitLabel = "ورود",
                        showDisplayName = false,
                        palette = palette,
                        error = error,
                        busy = busy,
                        onSubmit = { u, p, _ -> doLogin(u, p, serverUrl) },
                        onSwitch = { screen = Screen.Register },
                        switchPrefix = "حساب نداری؟ ",
                        switchAction = "ثبت‌نام کن",
                    )

                    Screen.Register -> AuthForm(
                        title = "حساب بساز",
                        subtitle = "نام و رمز عبورت را بنویس تا حسابت ساخته شود",
                        submitLabel = "ثبت‌نام",
                        showDisplayName = true,
                        palette = palette,
                        error = error,
                        busy = busy,
                        onSubmit = { u, p, n -> doRegister(u, p, n, serverUrl) },
                        onSwitch = { screen = Screen.Login },
                        switchPrefix = "حساب داری؟ ",
                        switchAction = "وارد شو",
                    )

                    Screen.Home -> HomeScreen(
                        displayName = displayName,
                        username = username,
                        palette = palette,
                        isAdmin = isAdmin,
                        themeMode = themeMode,
                        onThemeModeChange = { mode ->
                            prefs.themeMode = mode
                            themeMode = mode
                        },
                        token = prefs.token,
                        onProfileSaved = { newUser, newName ->
                            prefs.username = newUser
                            prefs.displayName = newName
                            username = newUser
                            displayName = newName
                        },
                        serverUrl = serverUrl,
                        onServerUrlChange = { serverUrl = it },
                        onSaveServerUrl = { prefs.serverUrl = serverUrl },
                        onJoin = { code ->
                            if (code.isBlank()) {
                                error = "کد کلاس را بنویس"
                            } else {
                                error = null
                                screen = Screen.InClass(code.trim())
                            }
                        },
                        onCreate = { screen = Screen.InClass(null) },
                        onLogout = {
                            prefs.clearAuth()
                            try {
                                avatarFile(context).delete()
                            } catch (e: Exception) {
                            }
                            username = null
                            displayName = null
                            screen = Screen.Login
                        },
                        error = error,
                        busy = busy,
                    )

                    is Screen.InClass -> ClassScreen(
                        serverUrl = prefs.serverUrl,
                        code = s.code,
                        token = prefs.token,
                        onLeave = { screen = Screen.Home },
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthForm(
    title: String,
    subtitle: String,
    submitLabel: String,
    showDisplayName: Boolean,
    palette: AppPalette,
    error: String?,
    busy: Boolean,
    onSubmit: (String, String, String) -> Unit,
    onSwitch: () -> Unit,
    switchPrefix: String,
    switchAction: String,
) {
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    // فیلدهای مینیمال طرح ج: فقط خط زیر، بدون کادر.
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        disabledContainerColor = Color.Transparent,
        focusedIndicatorColor = palette.primary,
        unfocusedIndicatorColor = palette.muted.copy(alpha = 0.4f),
        focusedTextColor = palette.text,
        unfocusedTextColor = palette.text,
        focusedPlaceholderColor = palette.muted,
        unfocusedPlaceholderColor = palette.muted,
        cursorColor = palette.primary,
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (palette.isDark) Color(0xFF0B1220) else Color.White)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 48.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(40.dp))
        // لوگو: مربع مشکی در لایت، مربع سفید در دارک.
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(if (palette.isDark) Color.White else Color(0xFF111827)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "ک",
                color = if (palette.isDark) Color(0xFF111827) else Color.White,
                fontSize = 52.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(36.dp))
        Text(
            title,
            color = palette.text,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Text(subtitle, color = palette.muted, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(40.dp))
        if (showDisplayName) {
            TextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("نام نمایشی (مثلاً محمد محمدی)") },
                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, tint = palette.muted) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
        TextField(
            value = user,
            onValueChange = { user = it },
            placeholder = { Text("نام کاربری (انگلیسی)") },
            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, tint = palette.muted) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        TextField(
            value = pass,
            onValueChange = { pass = it },
            placeholder = { Text("رمز عبور") },
            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = palette.muted) },
            trailingIcon = {
                IconButton(onClick = { showPass = !showPass }) {
                    Icon(
                        if (showPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (showPass) "پنهان کردن رمز" else "نمایش رمز",
                        tint = palette.muted,
                    )
                }
            },
            visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Spacer(Modifier.height(16.dp))
            Text(error, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(56.dp))
        Button(
            onClick = { onSubmit(user, pass, name) },
            enabled = !busy,
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (palette.isDark) Color.White else Color(0xFF111827),
                contentColor = if (palette.isDark) Color(0xFF111827) else Color.White,
            ),
            modifier = Modifier.fillMaxWidth().height(64.dp),
        ) { Text(if (busy) "صبر کن…" else submitLabel, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onSwitch, modifier = Modifier.fillMaxWidth()) {
            Text(switchPrefix, color = palette.muted)
            Text(switchAction, color = palette.primary, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "کلاسِ من • نسخه $APP_VERSION_NAME",
            color = palette.muted.copy(alpha = 0.6f),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private enum class HomeTab { Home, Classes }

/** عددهای لاتین را فارسی می‌کند: 12 -> ۱۲ */
private fun String.toFaDigits(): String =
    map { ch -> if (ch in '0'..'9') ('۰' + (ch - '0')) else ch }.joinToString("")

private fun formatLastJoined(millis: Long): String {
    val now = System.currentTimeMillis()
    val day = 24L * 60 * 60 * 1000
    val time = SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))
    val label = when {
        millis > now - day -> "امروز"
        millis > now - 2 * day -> "دیروز"
        else -> SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(millis))
    }
    return "$label $time".toFaDigits()
}

private val recentColors = listOf(
    Color(0xFF059669),
    Color(0xFFD97706),
    Color(0xFFDB2777),
    Color(0xFFEA580C),
)

/** عکس پروفایل — فقط روی همین گوشی ذخیره می‌شود (filesDir/avatar.jpg). */
private fun avatarFile(context: Context): File = File(context.filesDir, "avatar.jpg")

private fun loadAvatarBitmap(context: Context): Bitmap? {
    val f = avatarFile(context)
    if (!f.exists()) return null
    return try {
        BitmapFactory.decodeFile(f.absolutePath)
    } catch (e: Exception) {
        null
    }
}

private fun saveAvatarFromUri(context: Context, uri: Uri): Bitmap? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val original = BitmapFactory.decodeStream(input) ?: return null
            val maxSide = 512
            val scale = minOf(1f, maxSide / maxOf(original.width, original.height).toFloat())
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * scale).toInt(),
                    (original.height * scale).toInt(),
                    true,
                )
            } else {
                original
            }
            FileOutputStream(avatarFile(context)).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            scaled
        }
    } catch (e: Exception) {
        null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    displayName: String?,
    username: String?,
    palette: AppPalette,
    isAdmin: Boolean,
    themeMode: Int,
    onThemeModeChange: (Int) -> Unit,
    token: String?,
    onProfileSaved: (String, String) -> Unit,
    serverUrl: String,
    onServerUrlChange: (String) -> Unit,
    onSaveServerUrl: () -> Unit,
    onJoin: (String) -> Unit,
    onCreate: () -> Unit,
    onLogout: () -> Unit,
    error: String?,
    busy: Boolean,
) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val scope = rememberCoroutineScope()
    var avatarBitmap by remember { mutableStateOf(loadAvatarBitmap(context)) }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val bmp = saveAvatarFromUri(context, uri)
            if (bmp != null) {
                avatarBitmap = bmp
                // همگام‌سازی با سرور — عکس روی گوشی می‌ماند حتی اگر آپلود نشد.
                scope.launch(Dispatchers.IO) {
                    try {
                        val tk = token ?: return@launch
                        val bytes = avatarFile(context).readBytes()
                        val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                        val url = AuthApi(prefs.serverUrl).uploadAvatar(tk, dataUrl)
                        prefs.avatarUrl = url
                    } catch (e: Exception) {
                        // نادیده — عکس محلی سر جایش است
                    }
                }
            }
        }
    }
    var code by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(HomeTab.Home) }
    var showProfile by remember { mutableStateOf(false) }
    var showMessages by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var savedNote by remember { mutableStateOf(false) }
    var recents by remember { mutableStateOf(prefs.recentClasses) }
    var scheduled by remember { mutableStateOf<List<ScheduledClass>>(emptyList()) }
    var scheduledError by remember { mutableStateOf<String?>(null) }

    fun refreshScheduled() {
        scope.launch {
            try {
                val list = withContext(Dispatchers.IO) { AuthApi(prefs.serverUrl).listScheduled() }
                scheduled = list
                scheduledError = null
            } catch (e: Exception) {
                scheduledError = "گرفتن کلاس‌های زمان‌بندی‌شده ممکن نشد"
            }
        }
    }

    fun cancelScheduledClass(id: String) {
        val tk = token ?: return
        scope.launch {
            try {
                withContext(Dispatchers.IO) { AuthApi(prefs.serverUrl).cancelScheduled(tk, id) }
                refreshScheduled()
            } catch (e: Exception) {
                scheduledError = e.message ?: "لغو ممکن نشد"
            }
        }
    }

    LaunchedEffect(Unit) { refreshScheduled() }
    // گزارش آخرین کرش (اگر هست) تا بشود دید چرا برنامه پریده بود.
    val crashFile = remember { File(context.filesDir, "crash-last.txt") }
    var crashText by remember {
        mutableStateOf(
            try {
                if (crashFile.exists()) crashFile.readText() else null
            } catch (e: Exception) {
                null
            },
        )
    }
    // گزارش آخرین خطای رسانه (اگر موتور ویدیو/صدا راه نیفتاده باشد).
    val mediaFile = remember { File(context.filesDir, "media-last.txt") }
    var mediaText by remember {
        mutableStateOf(
            try {
                if (mediaFile.exists()) mediaFile.readText() else null
            } catch (e: Exception) {
                null
            },
        )
    }
    val navy = palette.text
    val muted = palette.muted
    val primary = palette.primary
    val primary2 = palette.primary2
    val navColors = NavigationBarItemDefaults.colors(
        selectedIconColor = palette.primary,
        selectedTextColor = palette.primary,
        indicatorColor = palette.indicator,
    )

    val filtered = remember(search, recents) {
        if (search.isBlank()) recents
        else recents.filter {
            it.title.contains(search, ignoreCase = true) ||
                it.code.contains(search.trim().uppercase(), ignoreCase = true)
        }
    }

    Scaffold(
        containerColor = palette.bg,
        bottomBar = {
            NavigationBar(containerColor = palette.navBar) {
                NavigationBarItem(
                    selected = tab == HomeTab.Home,
                    onClick = { tab = HomeTab.Home },
                    icon = { Icon(Icons.Filled.Home, contentDescription = "خانه") },
                    label = { Text("خانه") },
                    colors = navColors,
                )
                NavigationBarItem(
                    selected = tab == HomeTab.Classes,
                    onClick = { tab = HomeTab.Classes },
                    icon = { Icon(Icons.Filled.School, contentDescription = "کلاس‌ها") },
                    label = { Text("کلاس‌ها") },
                    colors = navColors,
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onCreate,
                    icon = {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = "ساختن کلاس",
                                tint = if (palette.isDark) Color(0xFF111827) else Color.White,
                            )
                        }
                    },
                    label = null,
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { showMessages = true },
                    icon = { Icon(Icons.Filled.ChatBubble, contentDescription = "پیام‌ها") },
                    label = { Text("پیام‌ها") },
                    colors = navColors,
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { showProfile = true },
                    icon = { Icon(Icons.Filled.Person, contentDescription = "پروفایل") },
                    label = { Text("پروفایل") },
                    colors = navColors,
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            if (tab == HomeTab.Home) {
                // سربرگ: آواتار، سلام، زنگوله
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap!!.asImageBitmap(),
                            contentDescription = "عکس پروفایل",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                (displayName?.firstOrNull() ?: username?.firstOrNull() ?: 'ک')
                                    .uppercaseChar().toString(),
                                color = if (palette.isDark) Color(0xFF111827) else Color.White,
                                fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "سلام، ${displayName ?: "دوست عزیز"}",
                            color = navy, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            if (recents.isEmpty()) "هنوز کلاسی نداری — با کد وارد شو"
                            else "${recents.size} کلاس در لیست توست".toFaDigits(),
                            color = muted, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(
                        onClick = { showNotifications = true },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White),
                    ) {
                        Icon(Icons.Filled.Notifications, contentDescription = "اعلان‌ها", tint = Color(0xFF4B5563))
                    }
                }
                Spacer(Modifier.height(16.dp))

                // جستجو در کلاس‌ها
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("جستجو در کلاس‌ها…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(18.dp))

                // کلاس‌های برنامه‌ریزی‌شده — بالای کلاس‌های من
                if (scheduled.isNotEmpty() || scheduledError != null) {
                    Text("کلاس‌های برنامه‌ریزی‌شده", color = navy, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    if (scheduledError != null) {
                        Text(scheduledError!!, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                    }
                    scheduled.forEach { s ->
                        ScheduledClassCard(
                            scheduled = s,
                            canCancel = s.createdBy == username || isAdmin,
                            onJoin = { s.code?.let { onJoin(it) } },
                            onCancel = { cancelScheduledClass(s.id) },
                            palette = palette,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                }

                // کلاس‌های من
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("کلاس‌های من", color = navy, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { tab = HomeTab.Classes }) {
                        Text("همه", color = primary, fontWeight = FontWeight.Bold)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (filtered.isEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.card),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Text(
                            if (search.isBlank()) "هنوز وارد هیچ کلاسی نشدی — کد کلاس را پایین بنویس."
                            else "چیزی پیدا نشد.",
                            color = muted, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                } else {
                    filtered.take(2).forEachIndexed { i, recent ->
                        RecentClassCard(
                            recent = recent,
                            color = recentColors[i % recentColors.size],
                            showJoinButton = i == 0,
                            onJoin = onJoin,
                            palette = palette,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))

                JoinCard(code = code, onCodeChange = { code = it }, onJoin = { onJoin(code) }, busy = busy, primary = primary, navy = navy, muted = muted, card = palette.card)
                Spacer(Modifier.height(12.dp))
                CreateCard(onCreate = onCreate, primary = primary, primary2 = primary2, navy = navy, muted = muted, cardBg = palette.createCardBg)
                if (error != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(16.dp))
                DiagnosticCards(context, crashFile, crashText, onCrashCleared = { crashText = null }, mediaFile, mediaText, onMediaCleared = { mediaText = null })
                Spacer(Modifier.height(20.dp))
                Text(
                    "کلاسِ من • نسخه $APP_VERSION_NAME • بومی (WebRTC)",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
            } else {
                // تب کلاس‌ها: لیست کامل + ورود + ساختن
                Text("کلاس‌های من", color = navy, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (recents.isEmpty()) "هنوز کلاسی نداری" else "${recents.size} کلاس".toFaDigits(),
                    color = muted, style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("جستجو در کلاس‌ها…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                if (filtered.isEmpty()) {
                    Text(
                        if (search.isBlank()) "هنوز وارد هیچ کلاسی نشدی." else "چیزی پیدا نشد.",
                        color = muted, style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    filtered.forEachIndexed { i, recent ->
                        RecentClassCard(
                            recent = recent,
                            color = recentColors[i % recentColors.size],
                            showJoinButton = false,
                            onJoin = onJoin,
                            palette = palette,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                JoinCard(code = code, onCodeChange = { code = it }, onJoin = { onJoin(code) }, busy = busy, primary = primary, navy = navy, muted = muted, card = palette.card)
                Spacer(Modifier.height(12.dp))
                CreateCard(onCreate = onCreate, primary = primary, primary2 = primary2, navy = navy, muted = muted, cardBg = palette.createCardBg)
                if (error != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showMessages) {
        ModalBottomSheet(onDismissRequest = { showMessages = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.ChatBubble, contentDescription = null, tint = primary)
                    Spacer(Modifier.width(8.dp))
                    Text("پیام‌ها", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "پیام‌ها داخل هر کلاس هستند. وارد یک کلاس شو تا چت آن را ببینی.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { showMessages = false; tab = HomeTab.Classes },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("رفتن به کلاس‌ها") }
            }
        }
    }

    if (showNotifications) {
        ModalBottomSheet(onDismissRequest = { showNotifications = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Notifications, contentDescription = null, tint = primary)
                    Spacer(Modifier.width(8.dp))
                    Text("اعلان‌ها", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Text("اعلان جدیدی نیست.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    if (showProfile) {
        ModalBottomSheet(onDismissRequest = { showProfile = false }) {
            var editName by remember { mutableStateOf(displayName ?: "") }
            var editUser by remember { mutableStateOf(username ?: "") }
            var savingProfile by remember { mutableStateOf(false) }
            var profileMsg by remember { mutableStateOf<String?>(null) }

            fun saveProfile() {
                val tk = token
                if (tk.isNullOrBlank()) {
                    profileMsg = "نشست معتبر نیست — دوباره وارد شو"
                    return
                }
                val newName = editName.trim()
                val newUser = editUser.trim()
                if (newName.isBlank()) {
                    profileMsg = "نام نمایشی را بنویس"
                    return
                }
                if (newUser.isBlank()) {
                    profileMsg = "نام کاربری را بنویس"
                    return
                }
                savingProfile = true
                profileMsg = null
                scope.launch {
                    try {
                        val updated = withContext(Dispatchers.IO) {
                            AuthApi(prefs.serverUrl).updateProfile(
                                tk,
                                displayName = if (newName != (displayName ?: "")) newName else null,
                                newUsername = if (newUser != (username ?: "")) newUser else null,
                            )
                        }
                        onProfileSaved(updated.username, updated.displayName)
                        profileMsg = "ذخیره شد"
                    } catch (e: Exception) {
                        profileMsg = e.message ?: "خطایی رخ داد"
                    } finally {
                        savingProfile = false
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // عکس پروفایل — روی همین گوشی ذخیره می‌شود
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap!!.asImageBitmap(),
                        contentDescription = "عکس پروفایل",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(palette.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            (displayName?.firstOrNull() ?: username?.firstOrNull() ?: 'ک')
                                .uppercaseChar().toString(),
                            color = if (palette.isDark) Color(0xFF111827) else Color.White,
                            fontSize = 32.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { avatarPicker.launch("image/*") }) { Text("تغییر عکس") }
                    if (avatarBitmap != null) {
                        TextButton(onClick = {
                            try {
                                avatarFile(context).delete()
                            } catch (e: Exception) {
                            }
                            avatarBitmap = null
                            prefs.avatarUrl = null
                            // حذف از سرور هم — بقیه دیگر عکست را نمی‌بینند.
                            scope.launch(Dispatchers.IO) {
                                try {
                                    val tk = token
                                    if (tk != null) AuthApi(prefs.serverUrl).deleteAvatar(tk)
                                } catch (e: Exception) {
                                    // نادیده — عکس محلی پاک شده است
                                }
                            }
                        }) { Text("حذف عکس", color = MaterialTheme.colorScheme.error) }
                    }
                }
                if (isAdmin) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.primary)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            "مدیر",
                            color = if (palette.isDark) Color(0xFF111827) else Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it; profileMsg = null },
                    label = { Text("نام نمایشی") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = editUser,
                    onValueChange = { editUser = it; profileMsg = null },
                    label = { Text("نام کاربری (انگلیسی)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { saveProfile() },
                    enabled = !savingProfile,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = if (palette.isDark) Color(0xFF111827) else Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (savingProfile) "در حال ذخیره…" else "ذخیره‌ی مشخصات", fontWeight = FontWeight.Bold) }
                if (profileMsg != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        profileMsg!!,
                        color = if (profileMsg == "ذخیره شد") palette.primary else MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    "تم برنامه",
                    color = navy,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    listOf(0 to "سیستم", 1 to "روشن", 2 to "تاریک").forEach { (mode, label) ->
                        val selected = themeMode == mode
                        Button(
                            onClick = { onThemeModeChange(mode) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selected) palette.primary else Color.Transparent,
                                contentColor = if (selected) (if (palette.isDark) Color(0xFF111827) else Color.White) else palette.text,
                            ),
                            border = if (selected) null else BorderStroke(1.dp, palette.muted.copy(alpha = 0.5f)),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 10.dp),
                        ) { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("نسخه $APP_VERSION_NAME", color = muted, style = MaterialTheme.typography.bodySmall)
                if (isAdmin) {
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { onServerUrlChange(it); savedNote = false },
                        label = { Text("آدرس سرور") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onSaveServerUrl(); savedNote = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("ذخیره‌ی آدرس سرور") }
                    if (savedNote) {
                        Spacer(Modifier.height(8.dp))
                        Text("ذخیره شد", color = palette.primary, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onLogout,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("خروج از حساب", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** کارت یک کلاس برنامه‌ریزی‌شده: عنوان، کد، زمان شروع، ورود و لغو. */
@Composable
private fun ScheduledClassCard(
    scheduled: ScheduledClass,
    canCancel: Boolean,
    onJoin: () -> Unit,
    onCancel: () -> Unit,
    palette: AppPalette,
) {
    val navy = palette.text
    val muted = palette.muted
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.AccessTime,
                        contentDescription = null,
                        tint = if (palette.isDark) Color(0xFF111827) else Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(scheduled.title, color = navy, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "شروع: ${formatFaDateTime(scheduled.startsAt)}" +
                            (scheduled.code?.let { " • کد $it" } ?: ""),
                        color = muted, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onJoin,
                    enabled = scheduled.code != null,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("ورود به کلاس", fontWeight = FontWeight.Bold) }
                if (canCancel) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp),
                    ) { Text("لغو", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

/** کارت یک کلاس اخیر: حرف اول عنوان، کد، آخرین ورود و دکمه‌ی ورود. */
@Composable
private fun RecentClassCard(
    recent: RecentClass,
    color: Color,
    showJoinButton: Boolean,
    onJoin: (String) -> Unit,
    palette: AppPalette,
) {
    val navy = palette.text
    val muted = palette.muted
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { onJoin(recent.code) },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(color),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        recent.title.firstOrNull()?.toString() ?: "ک",
                        color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(recent.title, color = navy, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AccessTime, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "کد ${recent.code} • آخرین ورود: ${formatLastJoined(recent.lastJoined)}",
                            color = muted, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            if (showJoinButton) {
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { onJoin(recent.code) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("ورود به کلاس", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** کارت ورود با کد کلاس. */
@Composable
private fun JoinCard(
    code: String,
    onCodeChange: (String) -> Unit,
    onJoin: () -> Unit,
    busy: Boolean,
    primary: Color,
    navy: Color,
    muted: Color,
    card: Color,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = card),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("ورود به کلاس", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = navy)
            Spacer(Modifier.height(4.dp))
            Text("کد ۶ حرفی کلاس را که معلم داده بنویس.", style = MaterialTheme.typography.bodySmall, color = muted)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = code,
                onValueChange = { onCodeChange(it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(6)) },
                placeholder = { Text("ABCDEF") },
                textStyle = TextStyle(
                    fontSize = 22.sp,
                    letterSpacing = 8.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onJoin,
                enabled = !busy,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primary),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("ورود به کلاس", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** کارت ساختن کلاس جدید. */
@Composable
private fun CreateCard(
    onCreate: () -> Unit,
    primary: Color,
    primary2: Color,
    navy: Color,
    muted: Color,
    cardBg: Color,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("معلمی؟ کلاس خودت را بساز", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = navy)
            Spacer(Modifier.height(4.dp))
            Text("عنوان کلاس را می‌نویسی، کد می‌گیری و لینکش را می‌فرستی.", style = MaterialTheme.typography.bodySmall, color = muted)
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onCreate,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primary2),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("ساختن کلاس جدید", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** کارت‌های گزارش کرش و خطای رسانه — فقط وقتی گزارشی هست. */
@Composable
private fun DiagnosticCards(
    context: Context,
    crashFile: File,
    crashText: String?,
    onCrashCleared: () -> Unit,
    mediaFile: File,
    mediaText: String?,
    onMediaCleared: () -> Unit,
) {
    if (crashText != null) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEE2E2)),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = Color(0xFF991B1B))
                    Spacer(Modifier.width(8.dp))
                    Text("برنامه دفعه‌ی قبل کرش کرد", fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    crashText.lines().take(6).joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF7F1D1D),
                )
                Spacer(Modifier.height(10.dp))
                Row {
                    OutlinedButton(onClick = { copyToClipboard(context, crashText) }) { Text("کپی گزارش کامل") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = {
                        try {
                            crashFile.delete()
                        } catch (e: Exception) {
                        }
                        onCrashCleared()
                    }) { Text("پاک کردن") }
                }
            }
        }
    }
    if (mediaText != null) {
        Spacer(Modifier.height(16.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEE2E2)),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Videocam, contentDescription = null, tint = Color(0xFF991B1B))
                    Spacer(Modifier.width(8.dp))
                    Text("ویدیو/صدا راه نیفتاد", fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    mediaText.lines().take(6).joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF7F1D1D),
                )
                Spacer(Modifier.height(10.dp))
                Row {
                    OutlinedButton(onClick = { copyToClipboard(context, mediaText) }) { Text("کپی گزارش کامل") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = {
                        try {
                            mediaFile.delete()
                        } catch (e: Exception) {
                        }
                        onMediaCleared()
                    }) { Text("پاک کردن") }
                }
            }
        }
    }
}

/** کارت تنظیمات سرور. */
