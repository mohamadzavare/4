package com.remy.kelaseman

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------- افراد ----------

@Composable
fun PeoplePanel(session: ClassSession) {
    var confirmRemove by remember { mutableStateOf<Participant?>(null) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .fillMaxHeight(0.8f),
    ) {
        if (session.isTeacher) {
            OutlinedButton(onClick = { session.muteAll() }) { Text("🔇 بی‌صدا کردن همه") }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("اتاق انتظار", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Switch(
                    checked = session.waitingRoomEnabled,
                    onCheckedChange = { session.setWaitingRoom(it) },
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "وقتی روشن است، شاگردها اول پشت در می‌مانند و تو تاییدشان می‌کنی.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (session.waitingPeers.isNotEmpty()) {
            Text(
                "در انتظار تایید (${faNum(session.waitingPeers.size)} نفر)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            for (p in session.waitingPeers) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PersonAvatar(avatar = session.avatarBitmaps[p.username], name = p.name)
                    Spacer(Modifier.width(8.dp))
                    Text(p.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { session.admitPeer(p.id) }) { Text("تایید", fontSize = 13.sp) }
                    TextButton(onClick = { session.denyPeer(p.id) }) {
                        Text("رد", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item {
                PersonRow(
                    name = session.displayName + " (تو)",
                    meta = if (session.isTeacher) "معلم" else "دانش‌آموز" + if (session.isViewer) " (بیننده)" else "",
                    hand = session.handRaised,
                    video = session.camOn,
                    audio = session.micOn,
                    avatar = session.avatarBitmaps[session.myUsername] ?: session.myLocalAvatar,
                    actions = {},
                )
            }
            items(session.participants, key = { it.id }) { p ->
                PersonRow(
                    name = p.name,
                    meta = (if (p.role == "teacher") "معلم" else "دانش‌آموز") +
                        (if (p.isViewer) " (بیننده)" else "") +
                        (if (session.presenters.contains(p.id)) " ✏️ ارائه‌دهنده" else ""),
                    hand = p.hand,
                    video = p.video,
                    audio = p.audio,
                    avatar = session.avatarBitmaps[p.username],
                    actions = {
                        if (session.isTeacher && p.role != "teacher") {
                            if (p.isViewer) {
                                TextButton(onClick = { session.promote(p.id) }) { Text("📹 ارتقا", fontSize = 12.sp) }
                            }
                            TextButton(onClick = {
                                session.setPresenter(p.id, !session.presenters.contains(p.id))
                            }) {
                                Text(if (session.presenters.contains(p.id)) "لغو ارائه" else "✏️ ارائه‌دهنده", fontSize = 12.sp)
                            }
                            TextButton(onClick = { confirmRemove = p }) {
                                Text("❌ حذف", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    },
                )
            }
        }
    }
    val target = confirmRemove
    if (target != null) {
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text("حذف از کلاس؟") },
            text = { Text("«${target.name}» از کلاس حذف شود؟") },
            confirmButton = {
                TextButton(onClick = {
                    session.removePeer(target.id)
                    confirmRemove = null
                }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = null }) { Text("لغو") }
            },
        )
    }
}

/** آواتار دایره‌ای کوچک — عکس سرور اگر هست، وگرنه حرف اول نام. */
@Composable
private fun PersonAvatar(avatar: Bitmap?, name: String, size: Int = 36) {
    if (avatar != null) {
        Image(
            bitmap = avatar.asImageBitmap(),
            contentDescription = "عکس $name",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
                .background(Color(0xFF6B7280)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name.firstOrNull()?.toString() ?: "؟",
                color = Color.White,
                fontSize = (size / 2).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun PersonRow(
    name: String,
    meta: String,
    hand: Boolean,
    video: Boolean,
    audio: Boolean,
    avatar: Bitmap? = null,
    actions: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PersonAvatar(avatar = avatar, name = name)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                (if (hand) "✋ " else "") + name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "$meta ${if (video) "📹" else ""} ${if (audio) "" else "🔇"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        actions()
    }
}

// ---------- چت ----------

@Composable
fun ChatPanel(session: ClassSession) {
    var text by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(session.chat.size) {
        if (session.chat.isNotEmpty()) listState.scrollToItem(session.chat.size - 1)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .fillMaxHeight(0.8f),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            if (session.chat.isEmpty()) {
                item { Text("هنوز پیامی نیست.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(session.chat) { m ->
                val isMe = m.id == session.myId
                Column {
                    Row {
                        Text(
                            m.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "  ${m.time}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(m.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("پیام بنویس…") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = {
                if (text.isNotBlank()) {
                    session.sendChat(text)
                    text = ""
                }
            }) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "ارسال")
            }
        }
    }
}

// ---------- تخته ----------

@Composable
fun BoardPanel(session: ClassSession) {
    val board = session.board
    val textMeasurer = rememberTextMeasurer()
    var pendingTextPos by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var textInput by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Text(
            if (session.isTeacher) "تو معلمی — روی تخته بنویس."
            else if (session.presenters.contains(session.myId)) "معلم به تو اجازه‌ی نوشتن روی تخته داده است."
            else "فقط معلم (و ارائه‌دهنده‌ای که معلم انتخاب کند) می‌تواند بنویسد.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for ((tool, label) in listOf(
                "pen" to "✏️ قلم",
                "eraser" to "🧽 پاک‌کن",
                "line" to "📏 خط",
                "rect" to "▭ مستطیل",
                "circle" to "⭕ دایره",
                "text" to "🔤 متن",
            )) {
                FilterChip(
                    selected = board.tool == tool,
                    onClick = { board.tool = tool },
                    label = { Text(label) },
                    enabled = board.canDraw,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 8.dp),
        ) {
            for (c in BOARD_COLORS) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(parseBoardColor(c))
                        .border(
                            width = if (board.color == c) 2.dp else 0.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                        )
                        .clickable(enabled = board.canDraw) { board.color = c },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ضخامت", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = board.size,
                onValueChange = { board.size = it },
                valueRange = 2f..12f,
                modifier = Modifier.weight(1f),
                enabled = board.canDraw,
            )
            IconButton(onClick = { session.clearBoard() }, enabled = board.canDraw) {
                Icon(Icons.Filled.Delete, contentDescription = "پاک کردن تخته")
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .background(Color.White, RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp)),
        ) {
            WhiteboardCanvas(
                state = board,
                textMeasurer = textMeasurer,
                onOp = session::sendBoardOp,
                onTextTap = { x, y -> pendingTextPos = x to y },
            )
        }
    }
    val pos = pendingTextPos
    if (pos != null) {
        AlertDialog(
            onDismissRequest = { pendingTextPos = null; textInput = "" },
            title = { Text("متن روی تخته") },
            text = {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    placeholder = { Text("متن را بنویس") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = textInput.trim()
                    if (t.isNotEmpty()) {
                        val op = BoardOp.TextOp(
                            color = board.color,
                            size = maxOf(14f, board.size * 4f),
                            x = pos.first,
                            y = pos.second,
                            text = t.take(200),
                        )
                        board.apply(op)
                        session.sendBoardOp(op)
                    }
                    pendingTextPos = null
                    textInput = ""
                }) { Text("ثبت") }
            },
            dismissButton = {
                TextButton(onClick = { pendingTextPos = null; textInput = "" }) { Text("لغو") }
            },
        )
    }
}

// ---------- آزمون ----------

@Composable
fun QuizPanel(session: ClassSession) {
    val quiz = session.quiz
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .fillMaxHeight(0.8f)
            .verticalScroll(rememberScrollState()),
    ) {
        if (quiz == null) {
            if (session.isTeacher) QuizCreateForm(session)
            else Text("آزمونی فعال نیست.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                (if (quiz.mode == "poll") "نظرسنجی: " else "آزمون: ") + quiz.question,
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            quiz.options.forEachIndexed { i, opt ->
                val isPicked = quiz.picked == i
                val isCorrect = quiz.revealedCorrect == i
                val revealed = quiz.revealedCorrect != null
                Button(
                    onClick = { session.answerQuiz(i) },
                    enabled = !session.isTeacher && !quiz.answered && !revealed,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when {
                            isCorrect -> Color(0xFF16A34A)
                            isPicked && revealed -> Color(0xFFDC2626)
                            isPicked -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.secondaryContainer
                        },
                        contentColor = when {
                            isCorrect || (isPicked && revealed) -> Color.White
                            isPicked -> MaterialTheme.colorScheme.onPrimary
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                ) { Text(opt, modifier = Modifier.fillMaxWidth()) }
            }
            if (quiz.revealedCorrect != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "پاسخ درست: ${quiz.options.getOrNull(quiz.revealedCorrect) ?: ""}",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF16A34A),
                )
            }
            val counts = quiz.counts
            if (counts != null) {
                Spacer(Modifier.height(8.dp))
                Text("نتایج — ${faNum(quiz.total)} پاسخ", style = MaterialTheme.typography.titleSmall)
                counts.forEachIndexed { i, c ->
                    val pct = if (quiz.total > 0) (c * 100 / quiz.total) else 0
                    Text(
                        "${quiz.options.getOrNull(i) ?: ""} — ${faNum(c)} نفر (${faNum(pct)}٪)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    LinearProgressIndicator(
                        progress = { if (quiz.total > 0) c.toFloat() / quiz.total else 0f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                    )
                }
            }
            if (session.isTeacher) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { session.revealQuiz() }) { Text("نمایش پاسخ درست و نتایج") }
                    OutlinedButton(onClick = { session.closeQuiz() }) { Text("بستن آزمون") }
                }
            } else if (quiz.answered) {
                Spacer(Modifier.height(8.dp))
                Text("پاسخت ثبت شد — منتظر اعلام نتیجه باش.")
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun QuizCreateForm(session: ClassSession) {
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "", "", "") }
    var correctIdx by remember { mutableStateOf<Int?>(null) } // null = نظرسنجی
    Text("ساختن آزمون / نظرسنجی", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = question,
        onValueChange = { question = it },
        label = { Text("سؤال") },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    options.forEachIndexed { i, opt ->
        OutlinedTextField(
            value = opt,
            onValueChange = { options[i] = it },
            label = { Text("گزینه‌ی ${faNum(i + 1)}") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
    }
    Text("پاسخ درست:", style = MaterialTheme.typography.bodyMedium)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable { correctIdx = null },
    ) {
        RadioButton(selected = correctIdx == null, onClick = { correctIdx = null })
        Text("بدون پاسخ درست (نظرسنجی)")
    }
    options.forEachIndexed { i, opt ->
        if (opt.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { correctIdx = i },
            ) {
                RadioButton(selected = correctIdx == i, onClick = { correctIdx = i })
                Text("گزینه‌ی ${faNum(i + 1)}: $opt", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = {
            val q = question.trim()
            val filled = options.mapIndexedNotNull { i, o -> if (o.isNotBlank()) i to o.trim() else null }
            if (q.isEmpty()) {
                session.notice = "سؤال را بنویس"
                return@Button
            }
            if (filled.size < 2) {
                session.notice = "حداقل دو گزینه بنویس"
                return@Button
            }
            val correct = correctIdx?.let { picked ->
                val pos = filled.indexOfFirst { it.first == picked }
                if (pos < 0) {
                    session.notice = "پاسخ درست را از بین گزینه‌های پرشده انتخاب کن"
                    return@Button
                }
                pos
            }
            session.createQuiz(q, filled.map { it.second }, correct)
            question = ""
            for (i in options.indices) options[i] = ""
            correctIdx = null
            session.notice = "سؤال به کلاس فرستاده شد"
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("فرستادن به کلاس") }
}

// ---------- فایل‌ها ----------

private fun fileIcon(name: String): ImageVector {
    val lower = name.lowercase()
    return when {
        lower.endsWith(".pdf") -> Icons.Filled.PictureAsPdf
        lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
            lower.endsWith(".gif") || lower.endsWith(".webp") -> Icons.Filled.Image
        else -> Icons.Filled.Description
    }
}

private fun queryFileName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (e: Exception) {
        null
    }
}

private fun openUrl(context: Context, session: ClassSession, url: String) {
    try {
        val uri = Uri.parse(url)
        val ext = MimeTypeMap.getFileExtensionFromUrl(url)
        val mime = ext?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.lowercase()) }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        session.notice = "باز کردن این فایل ممکن نشد"
    }
}

@Composable
fun FilesPanel(session: ClassSession) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val name = queryFileName(context, uri) ?: "file"
            session.uploadFile(uri, name)
        }
    }
    LaunchedEffect(Unit) { session.refreshFiles() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .fillMaxHeight(0.8f),
    ) {
        if (session.isTeacher) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { launcher.launch("*/*") }) { Text("آپلود فایل") }
                OutlinedButton(onClick = { openUrl(context, session, session.attendanceUrl()) }) {
                    Text("حضور و غیاب (CSV)")
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (session.files.isEmpty()) {
            Text("هنوز فایلی به اشتراک گذاشته نشده است.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(session.files, key = { it.url }) { f ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(fileIcon(f.name), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                    ) {
                        Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${f.size / 1024} KB • ${f.time}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { openUrl(context, session, session.fileUrl(f)) }) { Text("نمایش") }
                }
            }
        }
    }
}

// ---------- گروه‌ها (فقط معلم) ----------

@Composable
fun GroupsPanel(session: ClassSession) {
    var count by remember { mutableStateOf(2) }
    val assignments = remember { mutableStateMapOf<String, Int>() }
    val students = session.participants.filter { it.role == "student" }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .fillMaxHeight(0.85f)
            .verticalScroll(rememberScrollState()),
    ) {
        Text("تعداد گروه‌ها", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in 2..4) {
                FilterChip(
                    selected = count == n,
                    onClick = { count = n },
                    label = { Text(faNum(n)) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { session.createGroupsAuto(count) }, modifier = Modifier.fillMaxWidth()) {
            Text("تقسیم خودکار دانش‌آموزان")
        }
        Spacer(Modifier.height(12.dp))
        Text("یا دستی انتخاب کن:", style = MaterialTheme.typography.titleSmall)
        if (students.isEmpty()) {
            Text("هنوز دانش‌آموزی وارد نشده است.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        for (p in students) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = assignments.containsKey(p.id),
                    onCheckedChange = { checked ->
                        if (checked) assignments[p.id] = 1 else assignments.remove(p.id)
                    },
                )
                Text(p.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                for (n in 1..count) {
                    FilterChip(
                        selected = assignments[p.id] == n,
                        onClick = { assignments[p.id] = n },
                        label = { Text(faNum(n)) },
                        enabled = assignments.containsKey(p.id),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { session.createGroupsManual(assignments.toMap(), count) },
            enabled = assignments.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("ساختن گروه‌ها با انتخاب دستی") }
        if (session.groups.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("گروه‌های فعلی:", style = MaterialTheme.typography.titleSmall)
            for (g in session.groups) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${g.name} (${faNum(g.members.size)} نفر)", modifier = Modifier.weight(1f))
                    TextButton(onClick = { session.visitGroup(g.id) }) { Text("👀 سرکشی") }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { session.visitGroup("main") }) { Text("🏠 بازگشت به کلاس اصلی") }
                OutlinedButton(onClick = { session.endGroups() }) { Text("پایان گروه‌بندی") }
            }
            Spacer(Modifier.height(4.dp))
            Text("تو الان در: ${session.groupName}", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ---------- تکالیف ----------

@Composable
fun AssignmentsPanel(session: ClassSession) {
    LaunchedEffect(Unit) { session.loadAssignments() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .fillMaxHeight(0.85f)
            .verticalScroll(rememberScrollState()),
    ) {
        if (session.isTeacher) {
            AssignmentCreateForm(session)
            Spacer(Modifier.height(12.dp))
        }
        if (session.assignmentsLoading) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(8.dp))
        }
        if (session.assignmentsError != null) {
            Text(session.assignmentsError!!, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(8.dp))
        }
        if (session.assignments.isEmpty() && !session.assignmentsLoading) {
            Text("هنوز تکلیفی نیست.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        for (a in session.assignments) {
            AssignmentCard(session, a)
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AssignmentCreateForm(session: ClassSession) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var deadline by remember { mutableStateOf<Long?>(null) }
    Text("ساختن تکلیف", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text("عنوان تکلیف") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = description,
        onValueChange = { description = it },
        label = { Text("توضیح (اختیاری)") },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Text("مهلت (اختیاری)", style = MaterialTheme.typography.bodyMedium)
    DateTimePickerRow(
        value = deadline,
        onChange = { deadline = it },
        onClear = { deadline = null },
    )
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = {
            if (title.isBlank()) {
                session.notice = "عنوان تکلیف را بنویس"
                return@Button
            }
            session.createAssignment(title.trim(), description.trim(), deadline)
            title = ""
            description = ""
            deadline = null
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("ساختن تکلیف") }
}

@Composable
private fun AssignmentCard(session: ClassSession, a: Assignment) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showSubs by remember { mutableStateOf(false) }
    var submitText by remember { mutableStateOf("") }
    var pickedFileName by remember { mutableStateOf<String?>(null) }
    var pickedFile by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null) {
                    withContext(Dispatchers.Main) { session.notice = "خواندن فایل ممکن نشد" }
                    return@launch
                }
                if (bytes.size > 5 * 1024 * 1024) {
                    withContext(Dispatchers.Main) { session.notice = "فایل بزرگ‌تر از ۵ مگابایت است" }
                    return@launch
                }
                val name = queryFileName(context, uri) ?: "file"
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                withContext(Dispatchers.Main) {
                    pickedFileName = name
                    pickedFile = Triple(name, b64, mime)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { session.notice = "خواندن فایل ممکن نشد" }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(a.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (a.description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(a.description, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                if (a.deadline != null) "مهلت: ${formatFaDateTime(a.deadline)}" else "بدون مهلت",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (session.isTeacher) {
                Spacer(Modifier.height(8.dp))
                val subs = session.submissions[a.id]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "ارسال‌ها (${faNum(subs?.size ?: 0)})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        if (!showSubs) session.loadSubmissions(a.id)
                        showSubs = !showSubs
                    }) { Text(if (showSubs) "بستن" else "دیدن ارسال‌ها") }
                }
                if (showSubs) {
                    if (subs == null) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                    } else if (subs.isEmpty()) {
                        Text("هنوز کسی نفرستاده است.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        for (s in subs) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${s.displayName} (${s.username})",
                                    modifier = Modifier.weight(1f),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Checkbox(
                                    checked = s.done,
                                    onCheckedChange = { session.markSubmissionDone(a.id, s.username, it) },
                                )
                                Text("انجام شد", style = MaterialTheme.typography.bodySmall)
                            }
                            if (s.text.isNotBlank()) {
                                Text(s.text, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (s.fileName != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.Description,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        s.fileName,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 6.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    TextButton(onClick = {
                                        session.downloadSubmission(a.id, s.username, s.fileName)
                                    }) { Text("دانلود") }
                                }
                            }
                            Text(
                                "ارسال: ${formatFaDateTime(s.submittedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
                if (session.submittedByMe.contains(a.id)) {
                    Text("تکلیف ارسال شد.", fontWeight = FontWeight.Bold)
                } else {
                    OutlinedTextField(
                        value = submitText,
                        onValueChange = { submitText = it },
                        label = { Text("پاسخ متنی (اختیاری)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { fileLauncher.launch("*/*") }) {
                            Text(pickedFileName ?: "انتخاب فایل (اختیاری)")
                        }
                        if (pickedFileName != null) {
                            TextButton(onClick = {
                                pickedFileName = null
                                pickedFile = null
                            }) { Text("حذف فایل") }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val pf = pickedFile
                            if (submitText.isBlank() && pf == null) {
                                session.notice = "متن یا فایل را بنویس"
                                return@Button
                            }
                            session.submitAssignment(
                                a.id,
                                submitText.trim().takeIf { it.isNotEmpty() },
                                pf?.first,
                                pf?.second,
                                pf?.third,
                            )
                            submitText = ""
                            pickedFileName = null
                            pickedFile = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("ارسال تکلیف") }
                }
            }
        }
    }
}
