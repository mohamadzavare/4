package com.remy.kelaseman

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * صفحه‌ی کلاس — نیتیو (WebRTC واقعی + Compose)، بدون WebView.
 *
 * امضای composable مثل قبل مانده تا MainActivity دست نخورد:
 *   ClassScreen(serverUrl, code, token, onLeave)
 * - code برابر null یعنی ساختن کلاس (معلم): فرم عنوان نشان داده می‌شود.
 * - نام نمایشی از Prefs خوانده می‌شود.
 * - بازگشت (Back) یعنی خروج از کلاس (با تأیید).
 */
@Composable
fun ClassScreen(
    serverUrl: String,
    code: String?,
    token: String?,
    onLeave: () -> Unit,
) {
    val context = LocalContext.current
    val displayName = remember { Prefs(context).displayName ?: "مهمان" }
    val session = remember {
        ClassSession(context.applicationContext, serverUrl, token, displayName, code)
    }

    LaunchedEffect(onLeave) { session.onLeave = onLeave }
    DisposableEffect(Unit) { onDispose { session.dispose() } }

    // ورود به کلاس (فقط یک بار)؛ ساختن کلاس از فرم انجام می‌شود.
    LaunchedEffect(Unit) {
        if (code != null) session.joinClass(code)
    }

    BackHandler {
        if (session.phase == Phase.InRoom) session.requestLeave() else onLeave()
    }

    when (session.phase) {
        Phase.CreateForm -> CreateClassForm(session, onBack = onLeave)
        Phase.Connecting -> ConnectingScreen()
        Phase.Waiting -> WaitingScreen(session)
        Phase.Error -> ClassErrorScreen(session, joinCode = code, onBack = onLeave)
        Phase.InRoom -> ClassRoomUi(session)
    }
}
