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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
private const val APP_VERSION_NAME = "1.1.9"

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
            username = me.username
            displayName = me.displayName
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

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme {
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
                        title = "ورود به کلاسِ من",
                        submitLabel = "ورود",
                        showDisplayName = false,
                        serverUrl = serverUrl,
                        onServerUrlChange = { serverUrl = it },
                        error = error,
                        busy = busy,
                        onSubmit = { u, p, _ -> doLogin(u, p, serverUrl) },
                        onSwitch = { screen = Screen.Register },
                        switchLabel = "حساب نداری؟ ثبت‌نام کن",
                    )

                    Screen.Register -> AuthForm(
                        title = "ساختن حساب",
                        submitLabel = "ثبت‌نام",
                        showDisplayName = true,
                        serverUrl = serverUrl,
                        onServerUrlChange = { serverUrl = it },
                        error = error,
                        busy = busy,
                        onSubmit = { u, p, n -> doRegister(u, p, n, serverUrl) },
                        onSwitch = { screen = Screen.Login },
                        switchLabel = "حساب داری؟ وارد شو",
                    )

                    Screen.Home -> HomeScreen(
                        displayName = displayName,
                        username = username,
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
    submitLabel: String,
    showDisplayName: Boolean,
    serverUrl: String,
    onServerUrlChange: (String) -> Unit,
    error: String?,
    busy: Boolean,
    onSubmit: (String, String, String) -> Unit,
    onSwitch: () -> Unit,
    switchLabel: String,
) {
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        // سربرگ گرادیانی برند
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF4F46E5), Color(0xFF7C3AED), Color(0xFF9333EA)),
                    ),
                )
                .padding(20.dp),
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("ک", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "کلاسِ من",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "کلاس آنلاین — ویدیو، تخته، آزمون و حضور و غیاب",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text("با نام کاربری و رمز عبورت وارد شو یا حساب بساز.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = user,
            onValueChange = { user = it },
            label = { Text("نام کاربری (انگلیسی)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = pass,
            onValueChange = { pass = it },
            label = { Text("رمز عبور") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (showDisplayName) {
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("نام نمایشی (مثلاً محمد محمدی)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = serverUrl,
            onValueChange = onServerUrlChange,
            label = { Text("آدرس سرور") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "⚠️ این آدرس باید آدرس سرور مستقرشده‌ی خودت باشد (مثلاً آدرس آلتار). مقدار پیش‌فرض فقط جای نگه‌دارنده است.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        if (error != null) {
            Spacer(Modifier.height(12.dp))
            Text(error, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { onSubmit(user, pass, name) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "صبر کن…" else submitLabel) }
        TextButton(onClick = onSwitch, modifier = Modifier.fillMaxWidth()) { Text(switchLabel) }
    }
}

@Composable
private fun HomeScreen(
    displayName: String?,
    username: String?,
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
    var code by remember { mutableStateOf("") }
    var savedNote by remember { mutableStateOf(false) }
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
    val navy = Color(0xFF111827)
    val muted = Color(0xFF6B7280)
    val indigo = Color(0xFF4F46E5)
    val violet = Color(0xFF7C3AED)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF6F7FB)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            // نوار بالای برنامه: نشان، نام، نسخه و خروج
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(indigo, violet))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("ک", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("کلاسِ من", color = navy, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("کلاس آنلاین • رایگان", color = muted, style = MaterialTheme.typography.bodySmall)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                ) {
                    Text("نسخه $APP_VERSION_NAME", color = muted, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onLogout) { Text("خروج", color = muted) }
            }
            Spacer(Modifier.height(18.dp))

            // بنر سلام با امکانات
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1E1B4B), indigo, violet)))
                    .padding(22.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(150.dp)
                        .align(Alignment.TopEnd)
                        .background(Color.White.copy(alpha = 0.07f), CircleShape),
                )
                Column {
                    Text(
                        "سلام، ${displayName ?: "دوست عزیز"} 👋",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "@${username ?: "—"} • آماده‌ای؟ یه کلاس انتخاب کن.",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FeaturePill("🎥 ویدیو زنده")
                        FeaturePill("📋 تخته‌ی تعاملی")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FeaturePill("📝 آزمون")
                        FeaturePill("✅ حضورغیاب")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            // کارت ورود با کد
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("🎯 ورود به کلاس", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = navy)
                    Spacer(Modifier.height(4.dp))
                    Text("کد ۶ حرفی کلاس را که معلم داده بنویس.", style = MaterialTheme.typography.bodySmall, color = muted)
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(6) },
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
                        onClick = { onJoin(code) },
                        enabled = !busy,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = indigo),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("ورود به کلاس ✅", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
            }
            Spacer(Modifier.height(12.dp))

            // کارت ساختن کلاس
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEEF2FF)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("👩‍🏫 معلمی؟ کلاس خودت را بساز", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = navy)
                    Spacer(Modifier.height(4.dp))
                    Text("عنوان کلاس را می‌نویسی، کد می‌گیری و لینکش را می‌فرستی.", style = MaterialTheme.typography.bodySmall, color = muted)
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onCreate,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = violet),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("ساختن کلاس جدید 🚀", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
            }
            if (error != null) {
                Spacer(Modifier.height(12.dp))
                Text(error, color = MaterialTheme.colorScheme.error)
            }

            // کارت گزارش کرش (فقط وقتی دفعه‌ی قبل برنامه پریده باشد)
            if (crashText != null) {
                Spacer(Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEE2E2)),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("⚠️ برنامه دفعه‌ی قبل کرش کرد", fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            crashText!!.lines().take(6).joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF7F1D1D),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row {
                            OutlinedButton(onClick = {
                                copyToClipboard(context, crashText!!)
                            }) { Text("کپی گزارش کامل") }
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = {
                                try {
                                    crashFile.delete()
                                } catch (e: Exception) {
                                }
                                crashText = null
                            }) { Text("پاک کردن") }
                        }
                    }
                }
            }

            // کارت گزارش رسانه (فقط وقتی موتور ویدیو/صدا راه نیفتاده باشد)
            if (mediaText != null) {
                Spacer(Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEE2E2)),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("🎙️📷 ویدیو/صدا راه نیفتاد", fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            mediaText!!.lines().take(6).joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF7F1D1D),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row {
                            OutlinedButton(onClick = {
                                copyToClipboard(context, mediaText!!)
                            }) { Text("کپی گزارش کامل") }
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = {
                                try {
                                    mediaFile.delete()
                                } catch (e: Exception) {
                                }
                                mediaText = null
                            }) { Text("پاک کردن") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            // تنظیمات سرور
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("⚙️ تنظیمات سرور", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = navy)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { onServerUrlChange(it); savedNote = false },
                        label = { Text("آدرس سرور") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "کلاس از روی سرور خودت اجرا می‌شود؛ اگر این آدرس اشتباه باشد کلاس باز نمی‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { onSaveServerUrl(); savedNote = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("ذخیره‌ی آدرس سرور") }
                    if (savedNote) {
                        Spacer(Modifier.height(8.dp))
                        Text("✓ ذخیره شد", color = indigo, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "کلاسِ من • نسخه $APP_VERSION_NAME • بومی (WebRTC)",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun FeaturePill(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.18f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}
