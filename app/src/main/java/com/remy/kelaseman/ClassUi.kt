package com.remy.kelaseman

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.webrtc.EglBase
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

/**
 * صفحه‌ی کلاس — نیتیو و بدون WebView.
 * ساختار: نوار بالا (فشرده) + ناحیه‌ی ویدیو + نوار کنترل ثابت پایین.
 * هیچ کنترل شناوری روی ویدیو نیست؛ پنل‌ها در BottomSheet با تب‌های اسکرول‌شونده‌اند.
 */

private val FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹".toCharArray()
fun faNum(n: Int): String = n.toString().map { if (it.isDigit()) FA_DIGITS[it - '0'] else it }.joinToString("")

enum class Panel(val title: String) {
    People("افراد"),
    Chat("چت"),
    Board("تخته"),
    Quiz("آزمون"),
    Files("فایل‌ها"),
    Assignments("تکالیف"),
    Groups("گروه‌ها"),
}

private data class TileInfo(
    val id: String,
    val name: String,
    val isMe: Boolean,
    val isTeacher: Boolean,
    val isViewer: Boolean,
    val videoEnabled: Boolean,
    val audioEnabled: Boolean,
    val handRaised: Boolean,
    val track: VideoTrack?,
    val mirror: Boolean,
    val avatar: Bitmap? = null,
    /** وضعیت اتصال ویدیو وقتی ترک نیست — برای اینکه به‌جای آواتارِ ساکت، علت دیده شود. */
    val connectionStatus: String? = null,
)

/** نمایش ترک ویدیوی WebRTC داخل Compose — renderer مال همین کامپوزبل است. */
@Composable
fun RtcVideoView(
    eglContext: EglBase.Context,
    track: VideoTrack?,
    mirror: Boolean,
    modifier: Modifier = Modifier,
) {
    val attachedTrack = remember { mutableStateOf<VideoTrack?>(null) }
    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglContext, null)
                setEnableHardwareScaler(true)
                setMirror(mirror)
            }
        },
        update = { renderer ->
            renderer.setMirror(mirror)
            val old = attachedTrack.value
            if (old !== track) {
                old?.removeSink(renderer)
                if (track != null) track.addSink(renderer)
                attachedTrack.value = track
            }
        },
        onRelease = { renderer ->
            attachedTrack.value?.removeSink(renderer)
            attachedTrack.value = null
            renderer.release()
        },
        modifier = modifier,
    )
}

/** گرادیان‌های آواتار — بر اساس نام کاربر یکی انتخاب می‌شود. */
private val AVATAR_GRADIENTS = listOf(
    listOf(Color(0xFF6B7280), Color(0xFF374151)),
    listOf(Color(0xFF059669), Color(0xFF047857)),
    listOf(Color(0xFFD97706), Color(0xFFB45309)),
    listOf(Color(0xFFDB2777), Color(0xFF9D174D)),
    listOf(Color(0xFFEA580C), Color(0xFFC2410C)),
)

@Composable
private fun VideoTile(
    info: TileInfo,
    eglContext: EglBase.Context?,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
) {
    val gradient = AVATAR_GRADIENTS[(info.name.hashCode() and 0x7fffffff) % AVATAR_GRADIENTS.size]
    val base = if (fill) modifier.fillMaxSize() else modifier.aspectRatio(16f / 9f)
    Box(
        modifier = base
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1E293B))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp)),
    ) {
        if (info.track != null && info.videoEnabled && eglContext != null) {
            RtcVideoView(eglContext, info.track, info.mirror, Modifier.fillMaxSize())
        } else {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (info.isViewer) {
                        Text("👁️", fontSize = 44.sp)
                    } else if (info.avatar != null) {
                        Image(
                            bitmap = info.avatar.asImageBitmap(),
                            contentDescription = "عکس ${info.name}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(32.dp)),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(32.dp))
                                .background(Brush.linearGradient(gradient)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = info.name.firstOrNull()?.toString() ?: "؟",
                                fontSize = 30.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                if (info.connectionStatus != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = info.connectionStatus,
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                    )
                }
            }
        }
        // نام — پایین راست، شیشه‌ای
        Text(
            text = info.name,
            color = Color.White,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
        // وضعیت صدا — پایین چپ، دایره‌ی قرمز
        if (!info.audioEnabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(26.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color(0xFFDC2626)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.MicOff,
                    contentDescription = "بی‌صدا",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        // نشان‌ها — بالا
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (info.isTeacher) {
                Text(
                    "معلم",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Color(0xFF111827), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            if (info.isViewer) {
                Text(
                    "بیننده",
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .background(Color(0xFF64748B), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            if (info.handRaised) {
                Text(
                    "✋",
                    fontSize = 18.sp,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun FloatingEmoji(reaction: FloatingReaction, onDone: (Long) -> Unit) {
    val offsetY = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    val xOffset = remember(reaction.key) { (((reaction.key % 7) - 3).toInt() * 26) }
    LaunchedEffect(reaction.key) {
        launch { offsetY.animateTo(-190f, tween(2400)) }
        launch { alpha.animateTo(0f, tween(2000, delayMillis = 500)) }
        delay(2500)
        onDone(reaction.key)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .offset { IntOffset(xOffset.dp.roundToPx(), offsetY.value.dp.roundToPx()) }
                .alpha(alpha.value),
        ) {
            Text(reaction.emoji, fontSize = 30.sp)
            Text(
                reaction.name,
                fontSize = 11.sp,
                color = Color.White,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassRoomUi(session: ClassSession) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    var panel by remember { mutableStateOf<Panel?>(null) }
    var lastReadChat by remember { mutableStateOf(0) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // درخواست دسترسی به میکروفن/دوربین — بعد از جواب، رسانه را دوباره راه می‌اندازد.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { session.retryMedia() }

    val notice = session.notice
    LaunchedEffect(notice) {
        if (notice != null) {
            session.notice = null
            snackbarHostState.showSnackbar(notice)
        }
    }
    // اگر پنل چت باز است، پیام‌های جدید خوانده حساب می‌شوند
    LaunchedEffect(session.chat.size) {
        if (panel == Panel.Chat) lastReadChat = session.chat.size
    }
    val unreadChat = (session.chat.size - lastReadChat).coerceAtLeast(0)

    val meTile = TileInfo(
        id = "me",
        name = session.displayName + " (تو)",
        isMe = true,
        isTeacher = session.isTeacher,
        isViewer = session.isViewer,
        videoEnabled = session.camOn,
        audioEnabled = session.micOn,
        handRaised = session.handRaised,
        track = session.localVideoTrack,
        mirror = session.isFrontCamera,
        avatar = session.avatarBitmaps[session.myUsername] ?: session.myLocalAvatar,
    )
    val peerTiles = session.sameGroupParticipants.map { p ->
        val peerTrack = session.remoteVideoTracks[p.id]
        val ice = session.iceStates[p.id]
        val status = when {
            peerTrack != null -> null
            ice == "CONNECTED" || ice == "COMPLETED" -> "متصل شد ولی ویدیو نرسید"
            ice == "FAILED" -> "اتصال ویدیو ناموفق"
            ice == "DISCONNECTED" -> "اتصال ویدیو قطع شد"
            else -> "در حال اتصال ویدیو…"
        }
        TileInfo(
            id = p.id,
            name = p.name,
            isMe = false,
            isTeacher = p.role == "teacher",
            isViewer = p.isViewer,
            videoEnabled = p.video,
            audioEnabled = p.audio,
            handRaised = p.hand,
            track = peerTrack,
            mirror = false,
            avatar = session.avatarBitmaps[p.username],
            connectionStatus = status,
        )
    }
    val tiles = listOf(meTile) + peerTiles
    val cols = when (tiles.size) {
        1 -> 1
        in 2..4 -> 2
        else -> 3
    }

    Scaffold(
        containerColor = Color(0xFF121212),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // ---------- نوار بالا: تیره، فشرده ----------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = session.title.ifBlank { "کلاسِ من" },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF1E293B),
                    modifier = Modifier.clickable {
                        clipboard.setText(AnnotatedString(session.inviteLink))
                        session.notice = "🔗 لینک ورود کپی شد"
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = "کپی لینک",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            session.code ?: "",
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
                Text(
                    "👥 ${faNum(session.participants.size + 1)}",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 8.dp),
                )
                if (session.isTeacher) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFDC2626),
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .clickable { session.requestEndClass() },
                    ) {
                        Text(
                            "پایان کلاس",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // ---------- کارت دسترسی به میکروفن/دوربین ----------
            if (session.mediaBlocked) {
                Surface(
                    color = Color(0xFF1F2937),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "میکروفن و دوربین خاموش‌اند",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "دسترسی داده نشده؛ برای اینکه صدا و تصویرت برسد، دسترسی را بده.",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    permissionLauncher.launch(
                                        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
                                    )
                                },
                            ) { Text("دادن دسترسی") }
                            OutlinedButton(onClick = { openAppSettings(context) }) {
                                Text("تنظیمات گوشی", color = Color.White)
                            }
                        }
                    }
                }
            }

            // ---------- کارت خطای موتور رسانه ----------
            if (session.mediaFailure != null) {
                Surface(
                    color = Color(0xFF7F1D1D),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "موتور ویدیو/صدا راه نیفتاد",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            session.mediaFailure ?: "",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { session.retryMedia() }) { Text("تلاش دوباره") }
                    }
                }
            }

            // ---------- بنر گروه / بیننده ----------
            if (session.myGroup != "main") {
                Surface(
                    color = Color(0xFF1F2937),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "تو در «${session.groupName}» هستی — فقط اعضای همین گروه را می‌بینی و می‌شنوی",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        if (session.isTeacher) {
                            TextButton(onClick = { session.visitGroup("main") }) { Text("بازگشت", color = Color.White) }
                        }
                    }
                }
            }
            if (session.isViewer) {
                Text(
                    "👁️ تو به‌عنوان بیننده وارد شدی (ظرفیت ویدیو پر است) — صدایت می‌رسد، ویدیو نداری؛ معلم می‌تواند تو را ارتقا دهد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
            }

            // ---------- ناحیه‌ی ویدیو ----------
            Box(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // اشتراک صفحه‌ی هم‌کلاسی (اگر کسی به اشتراک گذاشته باشد)
                    val screenTrack = session.screenVideoTrack
                    val egl = session.eglContext
                    if (screenTrack != null && egl != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black),
                        ) {
                            RtcVideoView(egl, screenTrack, false, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                            Text(
                                "🖥️ اشتراک صفحه‌ی ${session.screenSharerName ?: ""}",
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (tiles.size == 1) {
                        // یک نفره: کاشی کل ناحیه را پر می‌کند (بدون فضای سفید اضافه)
                        Box(modifier = Modifier.weight(1f).padding(12.dp)) {
                            VideoTile(tiles[0], session.eglContext, fill = true)
                        }
                    } else if (tiles.size == 2) {
                        // دو نفره: کاشی‌ها روی هم، هر کدام نصف صفحه — کنار هم کوچک می‌شدند.
                        Column(
                            modifier = Modifier.weight(1f).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                VideoTile(tiles[0], session.eglContext, fill = true)
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                VideoTile(tiles[1], session.eglContext, fill = true)
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(cols),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            items(tiles, key = { it.id }) { tile ->
                                VideoTile(tile, session.eglContext)
                            }
                        }
                    }
                }
                // واکنش‌های شناور روی ویدیو
                for (reaction in session.floatingReactions) {
                    FloatingEmoji(reaction, session::removeFloatingReaction)
                }
            }

            // ---------- نوار کنترل پایین: قرص شناور + ردیف ابزار ----------
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // قرص اصلی: میکروفن، دوربین، چرخش، دست، خروج
                Surface(
                    color = Color(0xFF1E293B).copy(alpha = 0.95f),
                    shape = RoundedCornerShape(32.dp),
                    shadowElevation = 8.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RoundControlButton(
                            bg = if (session.micOn) Color(0xFF334155) else Color(0xFFDC2626),
                            onClick = { session.toggleMic() },
                        ) {
                            Icon(
                                imageVector = if (session.micOn) Icons.Filled.Mic else Icons.Filled.MicOff,
                                contentDescription = "میکروفن",
                                tint = Color.White,
                            )
                        }
                        RoundControlButton(
                            bg = if (session.camOn) Color(0xFF334155) else Color(0xFFDC2626),
                            onClick = { session.toggleCam() },
                        ) {
                            Icon(
                                imageVector = if (session.camOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                                contentDescription = "دوربین",
                                tint = Color.White,
                            )
                        }
                        if (session.localVideoTrack != null) {
                            RoundControlButton(
                                bg = Color(0xFF334155),
                                onClick = { session.switchCamera() },
                            ) {
                                Icon(Icons.Filled.Cameraswitch, contentDescription = "چرخش دوربین", tint = Color.White)
                            }
                        }
                        RoundControlButton(
                            bg = if (session.handRaised) Color(0xFF111827) else Color(0xFF334155),
                            onClick = { session.toggleHand() },
                        ) {
                            Icon(Icons.Filled.PanTool, contentDescription = "دست بلند کردن", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        RoundControlButton(
                            bg = Color(0xFFDC2626),
                            onClick = { session.requestLeave() },
                        ) {
                            Icon(Icons.Filled.CallEnd, contentDescription = "خروج", tint = Color.White)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                // ردیف ابزار: چت، تخته، افراد، آزمون، فایل‌ها، گروه‌ها + واکنش‌ها
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolChip(
                        label = "چت",
                        badge = unreadChat,
                        active = panel == Panel.Chat,
                        onClick = {
                            panel = Panel.Chat
                            lastReadChat = session.chat.size
                        },
                    ) {
                        Icon(Icons.Filled.ChatBubble, contentDescription = "چت", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    ToolChip(
                        label = "تخته",
                        active = panel == Panel.Board,
                        onClick = { panel = Panel.Board },
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "تخته", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    ToolChip(
                        label = "افراد",
                        active = panel == Panel.People,
                        onClick = { panel = Panel.People },
                    ) {
                        Text("👥", fontSize = 16.sp)
                    }
                    ToolChip(
                        label = "آزمون",
                        active = panel == Panel.Quiz,
                        onClick = { panel = Panel.Quiz },
                    ) {
                        Icon(Icons.Filled.Quiz, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    ToolChip(
                        label = "فایل‌ها",
                        active = panel == Panel.Files,
                        onClick = { panel = Panel.Files },
                    ) {
                        Icon(Icons.Filled.Folder, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    ToolChip(
                        label = "تکالیف",
                        active = panel == Panel.Assignments,
                        onClick = { panel = Panel.Assignments },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Assignment, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    if (session.isTeacher) {
                        ToolChip(
                            label = "گروه‌ها",
                            active = panel == Panel.Groups,
                            onClick = { panel = Panel.Groups },
                        ) {
                            Icon(Icons.Filled.Group, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                    for (emoji in listOf("👍", "❤️", "👏")) {
                        ToolChip(
                            label = "",
                            onClick = { session.sendReaction(emoji) },
                        ) {
                            Text(emoji, fontSize = 16.sp)
                        }
                    }
                }
            }
        }

        // ---------- پنل پایین با تب‌های اسکرول‌شونده (هیچ برچسبی بریده نمی‌شود) ----------
        if (panel != null) {
            val currentPanel = panel!!
            val tabs = Panel.entries.filter { it != Panel.Groups || session.isTeacher }
            ModalBottomSheet(
                onDismissRequest = { panel = null },
                sheetState = sheetState,
            ) {
                Column(modifier = Modifier.fillMaxHeight(0.88f)) {
                    ScrollableTabRow(
                        selectedTabIndex = tabs.indexOf(currentPanel).coerceAtLeast(0),
                        edgePadding = 8.dp,
                    ) {
                        tabs.forEach { tab ->
                            Tab(
                                selected = tab == currentPanel,
                                onClick = {
                                    panel = tab
                                    if (tab == Panel.Chat) lastReadChat = session.chat.size
                                },
                                text = { Text(tab.title) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        IconButton(onClick = { panel = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "بستن")
                        }
                    }
                    when (currentPanel) {
                        Panel.People -> PeoplePanel(session)
                        Panel.Chat -> ChatPanel(session)
                        Panel.Board -> BoardPanel(session)
                        Panel.Quiz -> QuizPanel(session)
                        Panel.Files -> FilesPanel(session)
                        Panel.Assignments -> AssignmentsPanel(session)
                        Panel.Groups -> GroupsPanel(session)
                    }
                }
            }
        }

        // ---------- دیالوگ‌ها ----------
        if (session.showLeaveConfirm) {
            AlertDialog(
                onDismissRequest = { session.showLeaveConfirm = false },
                title = { Text("خروج از کلاس؟") },
                text = { Text("از کلاس خارج می‌شوی و اتصال ویدیو قطع می‌شود.") },
                confirmButton = {
                    TextButton(onClick = { session.confirmLeave() }) {
                        Text("خروج", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { session.showLeaveConfirm = false }) { Text("لغو") }
                },
            )
        }
        if (session.showEndClassConfirm) {
            AlertDialog(
                onDismissRequest = { session.showEndClassConfirm = false },
                title = { Text("پایان کلاس برای همه؟") },
                text = { Text("کلاس برای همه‌ی شرکت‌کنندگان تمام می‌شود و همه خارج می‌شوند.") },
                confirmButton = {
                    TextButton(onClick = { session.confirmEndClass() }) {
                        Text("پایان کلاس", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { session.showEndClassConfirm = false }) { Text("لغو") }
                },
            )
        }
    }
}

/** دکمه‌ی گرد کنترل اصلی (میکروفن/دوربین/دست/خروج) — داخل قرص شناور پایین. */
@Composable
private fun RoundControlButton(
    bg: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(bg),
    ) { content() }
}

/** چیپ ابزار (چت/تخته/افراد/آزمون/فایل‌ها/واکنش) — ردیف دوم پایین. */
@Composable
private fun ToolChip(
    label: String,
    onClick: () -> Unit,
    active: Boolean = false,
    badge: Int = 0,
    content: @Composable () -> Unit,
) {
    BadgedBox(
        badge = {
            if (badge > 0) Badge { Text(faNum(badge), fontSize = 10.sp) }
        },
    ) {
        Surface(
            color = if (active) Color(0xFF111827) else Color(0xFF1E293B),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.clickable(onClick = onClick),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                content()
                if (label.isNotEmpty()) {
                    Text(label, color = Color.White, fontSize = 12.sp)
                }
            }
        }
    }
}

/** صفحه‌ی تنظیمات دسترسی‌های برنامه را باز می‌کند (وقتی «دیگر نپرس» انتخاب شده باشد). */
private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    context.startActivity(intent)
}

/** فرم ساختن کلاس (وقتی code برابر null است — معلم). */
@Composable
fun CreateClassForm(session: ClassSession, onBack: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var waitingRoom by remember { mutableStateOf(false) }
    var scheduleLater by remember { mutableStateOf(false) }
    var startsAt by remember { mutableStateOf<Long?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF111827)),
            contentAlignment = Alignment.Center,
        ) {
            Text("ک", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
        Text("ساختن کلاس جدید", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "عنوان کلاس را بنویس؛ بعد کد ۶ حرفی می‌گیری و می‌توانی لینکش را برای شاگردها بفرستی.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("عنوان کلاس (مثلاً ریاضی هشتم)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = waitingRoom, onCheckedChange = { waitingRoom = it })
            Text("اتاق انتظار — ورود شاگردها با تایید من", modifier = Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = scheduleLater,
                onCheckedChange = {
                    scheduleLater = it
                    if (it && startsAt == null) startsAt = defaultScheduleTime()
                },
            )
            Text("زمان‌بندی برای بعد", modifier = Modifier.weight(1f))
        }
        if (scheduleLater) {
            Spacer(Modifier.height(8.dp))
            Text("زمان شروع کلاس", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            DateTimePickerRow(value = startsAt, onChange = { startsAt = it })
        }
        Spacer(Modifier.height(16.dp))
        if (session.scheduleDone) {
            Text(
                session.scheduleMessage ?: "کلاس زمان‌بندی شد",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("بازگشت به خانه") }
        } else {
            Button(
                onClick = {
                    if (scheduleLater) {
                        val t = title.ifBlank { "کلاس من" }
                        val at = startsAt
                        if (at == null) {
                            session.setScheduleError("زمان شروع را انتخاب کن")
                            return@Button
                        }
                        session.scheduleClass(t, at)
                    } else {
                        session.createClass(title, waitingRoom)
                    }
                },
                enabled = !session.scheduling,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (session.scheduling) "در حال زمان‌بندی…" else if (scheduleLater) "زمان‌بندی کلاس" else "ساختن کلاس") }
            if (session.scheduleMessage != null && !session.scheduleDone) {
                Spacer(Modifier.height(8.dp))
                Text(session.scheduleMessage!!, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("بازگشت") }
        }
        if (session.error != null) {
            Spacer(Modifier.height(12.dp))
            Text(session.error!!, color = MaterialTheme.colorScheme.error)
        }
    }
}

/** صفحه‌ی «در انتظار تایید معلم» — وقتی کلاس اتاق انتظار دارد. */
@Composable
fun WaitingScreen(session: ClassSession) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text("در انتظار تایید معلم…", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "معلم کلاس باید ورودت را تایید کند؛ کمی صبر کن.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = { session.cancelWaiting() }, modifier = Modifier.fillMaxWidth()) {
            Text("لغو و بازگشت به خانه")
        }
    }
}

/** صفحه‌ی «در حال اتصال». */
@Composable
fun ConnectingScreen() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(12.dp))
        Text("در حال ورود به کلاس…")
    }
}

/** صفحه‌ی خطا با تلاش دوباره و بازگشت. */
@Composable
fun ClassErrorScreen(session: ClassSession, joinCode: String?, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("وارد کلاس نشد", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(session.error ?: "خطایی رخ داد", color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                if (joinCode != null) session.joinClass(joinCode) else session.showCreateForm()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (joinCode != null) "تلاش دوباره" else "بازگشت به ساخت کلاس") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("بازگشت به خانه") }
    }
}

// کپی لینک به کلیپ‌بورد سیستم (برای استفاده‌ی مستقیم از Context در جاهای دیگر)
fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("kelasa-link", text))
}
