package com.remy.kelaseman

import android.Manifest
import android.app.DownloadManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription
import org.webrtc.VideoTrack
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** مرحله‌ی صفحه‌ی کلاس. */
enum class Phase { CreateForm, Connecting, Waiting, InRoom, Error }

data class QuizState(
    val id: String,
    val question: String,
    val options: List<String>,
    val mode: String, // quiz | poll
    val answered: Boolean = false,
    val picked: Int? = null,
    val counts: List<Int>? = null,
    val total: Int = 0,
    val revealedCorrect: Int? = null,
)

data class FloatingReaction(val key: Long, val emoji: String, val name: String)

/**
 * نشست کلاس — مالک SignalingClient و RtcClient و همه‌ی stateهای صفحه.
 * منطق پیام‌ها دقیقاً آینه‌ی وب‌کلاینت (public/app.js) است تا کاربر وب و
 * اندروید در یک کلاس با هم کار کنند.
 *
 * نکته‌ی مهم: سرور پیام‌های chat/board/file/quiz را به فرستنده هم برمی‌گرداند؛
 * برای چت و آزمون فقط روی پیام دریافتی حساب می‌کنیم، و برای تخته echo خودمان
 * را نادیده می‌گیریم (ضربه را همان لحظه‌ی کشیدن، محلی رسم کرده‌ایم).
 */
class ClassSession(
    context: Context,
    private val serverUrl: String,
    private val token: String?,
    val displayName: String,
    private val initialCode: String?,
) {
    var onLeave: () -> Unit = {}

    private val appContext = context.applicationContext
    private val prefs = Prefs(appContext)
    private val httpBase = serverUrl.trim().trimEnd('/')
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // ---------- وضعیت اتصال و هویت ----------
    var phase by mutableStateOf(if (initialCode == null) Phase.CreateForm else Phase.Connecting)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
    var title by mutableStateOf("")
        private set
    var code by mutableStateOf<String?>(null)
        private set
    var myId by mutableStateOf<String?>(null)
        private set
    var role by mutableStateOf("")
        private set
    val isTeacher get() = role == "teacher"
    var teacherId by mutableStateOf<String?>(null)
        private set
    var isViewer by mutableStateOf(false)
        private set
    var myGroup by mutableStateOf("main")
        private set
    var groupName by mutableStateOf("کلاس اصلی")
        private set

    // ---------- شرکت‌کنندگان و رسانه ----------
    val participants = mutableStateListOf<Participant>()
    val sameGroupParticipants get() = participants.filter { it.group == myGroup }
    val presenters = mutableStateListOf<String>()
    var micOn by mutableStateOf(false)
        private set
    var camOn by mutableStateOf(false)
        private set
    /** مجوز میکروفن/دوربین داده نشده و رسانه راه نیفتاده — کارت دسترسی در اتاق نشان داده می‌شود. */
    var mediaBlocked by mutableStateOf(false)
        private set
    /** آخرین خطای راه‌اندازی موتور رسانه (برای نمایش در اتاق و گزارش در خانه). */
    var mediaFailure by mutableStateOf<String?>(null)
        private set
    var handRaised by mutableStateOf(false)
        private set
    var isFrontCamera by mutableStateOf(true)
        private set
    var localVideoTrack by mutableStateOf<VideoTrack?>(null)
        private set
    val remoteVideoTracks = mutableStateMapOf<String, VideoTrack?>()
    // آخرین وضعیت اتصال ICE هر همتا — برای تشخیص علت نیامدن ویدیوی دوردست.
    val iceStates = mutableStateMapOf<String, String>()
    var screenVideoTrack by mutableStateOf<VideoTrack?>(null)
        private set
    var screenSharerId by mutableStateOf<String?>(null)
        private set
    val screenSharerName: String?
        get() = screenSharerId?.let { id -> participants.find { it.id == id }?.name }

    // ---------- چت، تخته، فایل، آزمون، گروه، واکنش ----------
    val chat = mutableStateListOf<ChatMessage>()
    val board = WhiteboardState()
    val files = mutableStateListOf<ClassFile>()
    val groups = mutableStateListOf<BreakoutGroup>()
    var quiz by mutableStateOf<QuizState?>(null)
        private set
    val floatingReactions = mutableStateListOf<FloatingReaction>()

    // ---------- اتاق انتظار ----------
    /** کسانی که پشت در اتاق انتظارند (فقط معلم می‌بیند). */
    val waitingPeers = mutableStateListOf<Participant>()
    /** اتاق انتظار این کلاس روشن است یا نه (فقط معلم تغییرش می‌دهد). */
    var waitingRoomEnabled by mutableStateOf(false)
        private set

    // ---------- تکالیف ----------
    val assignments = mutableStateListOf<Assignment>()
    var assignmentsLoading by mutableStateOf(false)
        private set
    var assignmentsError by mutableStateOf<String?>(null)
        private set
    /** ارسال‌های هر تکلیف، به شناسه‌ی تکلیف (فقط سازنده‌ی کلاس می‌گیرد). */
    val submissions = mutableStateMapOf<String, List<Submission>>()
    /** تکلیف‌هایی که خودم فرستاده‌ام. */
    val submittedByMe = mutableStateListOf<String>()

    // ---------- زمان‌بندی ----------
    var scheduling by mutableStateOf(false)
        private set
    var scheduleDone by mutableStateOf(false)
        private set
    var scheduleMessage by mutableStateOf<String?>(null)
        private set

    // ---------- آواتارهای سرور (کش‌شده در filesDir/avatars) ----------
    val avatarBitmaps = mutableStateMapOf<String, Bitmap>()
    /** عکس محلی خودم (filesDir/avatar.jpg) — اگر روی سرور عکسی نباشد. */
    var myLocalAvatar by mutableStateOf<Bitmap?>(null)
        private set
    val myUsername: String? get() = prefs.username
    // ---------- دیالوگ‌ها ----------
    var showLeaveConfirm by mutableStateOf(false)
    var showEndClassConfirm by mutableStateOf(false)

    private var signaling: SignalingClient? = null
    private var rtc: RtcClient? = null
    private var pendingCreateTitle: String? = null
    private var pendingCreateWaitingRoom: Boolean = false
    private var pendingJoinCode: String? = initialCode
    @Volatile
    private var alreadyLeft = false
    @Volatile
    private var resourcesDisposed = false
    private var reactionCounter = 0L

    val canDrawBoard: Boolean get() = isTeacher || presenters.contains(myId)
    val inviteLink: String get() = "$httpBase/c/${code ?: ""}"
    val eglContext: org.webrtc.EglBase.Context? get() = rtc?.eglContext

    /** بازگشت به فرم ساختن کلاس (بعد از خطا در ساخت). */
    fun showCreateForm() {
        error = null
        phase = Phase.CreateForm
    }

    // ---------- ساخت / ورود ----------

    fun createClass(classTitle: String, waitingRoom: Boolean = false) {
        pendingCreateTitle = classTitle.ifBlank { "کلاس من" }
        pendingCreateWaitingRoom = waitingRoom
        pendingJoinCode = null
        phase = Phase.Connecting
        error = null
        connectWs()
    }

    fun joinClass(joinCode: String) {
        pendingJoinCode = joinCode.trim().uppercase()
        pendingCreateTitle = null
        phase = Phase.Connecting
        error = null
        connectWs()
    }

    private fun connectWs() {
        // آدرس خالی/خراب را همان اول رد کن: OkHttp روی URL خراب
        // IllegalArgumentException می‌اندازد و اگر گرفته نشود برنامه کرش می‌کند.
        if (serverUrl.isBlank()) {
            error = "آدرس سرور خالی است — در صفحه‌ی خانه آدرس سرور را بنویس و ذخیره کن"
            phase = Phase.Error
            return
        }
        // عمداً اینجا RtcClient ساخته نمی‌شود: موتور نیتیو WebRTC فقط بعد از
        // ورود به کلاس و در نخ جدا راه می‌افتد تا خرابی‌اش نتواند ساخت کلاس را بکشد.
        try {
            val client = SignalingClient(serverUrl, signalingListener)
            signaling = client
            client.connect()
        } catch (e: Throwable) {
            error = "اتصال برقرار نشد: ${e.message ?: "خطای ناشناخته"}"
            phase = Phase.Error
        }
    }

    private val signalingListener = object : SignalingClient.Listener {
        override fun onOpen() {
            val createTitle = pendingCreateTitle
            val joinCode = pendingJoinCode
            when {
                createTitle != null -> signaling?.send(
                    SignalingMessages.create(displayName, createTitle, token, pendingCreateWaitingRoom),
                )
                joinCode != null -> signaling?.send(SignalingMessages.join(joinCode, displayName, token))
            }
        }

        override fun onMessage(msg: Incoming) = handleMessage(msg)

        override fun onClosed() {
            if (phase == Phase.InRoom) notice = "اتصال به سرور قطع شد"
        }

        override fun onFailure(message: String) {
            if (phase == Phase.Connecting) {
                error = "به سرور وصل نشد — آدرس سرور و اینترنت را بررسی کن"
                phase = Phase.Error
            } else if (phase == Phase.InRoom) {
                notice = "اتصال به سرور قطع شد"
            }
        }
    }

    private val rtcListener = object : RtcClient.Listener {
        override fun onIceCandidate(peerKey: String, candidate: IceCandidate) {
            val peerId = peerKey.removePrefix("screen-")
            val json = SignalingMessages.iceJson(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex)
            signaling?.send(SignalingMessages.ice(peerId, json, peerKey.startsWith("screen-")))
        }

        override fun onLocalOffer(peerKey: String, sdp: SessionDescription) {
            val peerId = peerKey.removePrefix("screen-")
            val json = SignalingMessages.sdpJson(sdp.type.canonicalForm(), sdp.description)
            signaling?.send(SignalingMessages.offer(peerId, json, peerKey.startsWith("screen-")))
        }

        override fun onLocalAnswer(peerKey: String, sdp: SessionDescription) {
            val peerId = peerKey.removePrefix("screen-")
            val json = SignalingMessages.sdpJson(sdp.type.canonicalForm(), sdp.description)
            signaling?.send(SignalingMessages.answer(peerId, json, peerKey.startsWith("screen-")))
        }

        override fun onRemoteVideo(peerId: String, track: VideoTrack?) {
            if (track == null) remoteVideoTracks.remove(peerId) else remoteVideoTracks[peerId] = track
        }

        override fun onRemoteScreen(peerId: String, track: VideoTrack?) {
            screenVideoTrack = track
            screenSharerId = if (track == null) null else peerId
        }

        override fun onCameraFacingChanged(isFront: Boolean) {
            isFrontCamera = isFront
        }

        override fun onIceState(peerKey: String, state: org.webrtc.PeerConnection.IceConnectionState) {
            val peerId = peerKey.removePrefix("screen-")
            iceStates[peerId] = state.name
            if (state == org.webrtc.PeerConnection.IceConnectionState.FAILED ||
                state == org.webrtc.PeerConnection.IceConnectionState.DISCONNECTED
            ) {
                val name = participants.firstOrNull { it.id == peerId }?.name ?: peerId
                try {
                    val f = File(appContext.filesDir, "media-last.txt")
                    f.appendText("\nICE $state با $name ($peerId)")
                } catch (ignored: Exception) {
                }
                if (phase == Phase.InRoom) notice = "اتصال ویدیو با $name برقرار نشد ($state)"
            }
        }
    }

    // ---------- پیام‌های سرور ----------

    private fun handleMessage(msg: Incoming) {
        // خطا در پردازش یک پیام نباید برنامه را بکشد — پیام را نادیده می‌گیریم.
        try {
            handleMessageInner(msg)
        } catch (e: Exception) {
            if (phase == Phase.Connecting) {
                error = "پیام سرور خوانده نشد: ${e.message ?: "خطای ناشناخته"}"
                phase = Phase.Error
            } else {
                notice = "یک پیام خراب از سرور رسید و نادیده گرفته شد"
            }
        }
    }

    private fun handleMessageInner(msg: Incoming) {
        when (msg) {
            is Incoming.Created -> {
                myId = msg.id
                code = msg.code
                title = msg.title
                role = "teacher"
                teacherId = msg.id
                isViewer = false
                waitingRoomEnabled = pendingCreateWaitingRoom
                waitingPeers.clear()
                presenters.clear()
                presenters.add(msg.id)
                phase = Phase.InRoom
                prefs.addRecentClass(msg.code, msg.title)
                enterRoom()
            }
            is Incoming.Joined -> {
                myId = msg.id
                code = msg.code
                title = msg.title
                role = msg.role
                teacherId = msg.teacherId
                isViewer = msg.isViewer
                participants.clear()
                participants.addAll(msg.participants)
                presenters.clear()
                presenters.addAll(msg.presenters)
                groups.clear()
                groups.addAll(msg.groups)
                files.clear()
                files.addAll(msg.files)
                board.clear()
                msg.boardOps.forEach { board.applyJson(it) }
                quiz = msg.quiz?.let { QuizState(it.id, it.question, it.options, it.mode) }
                phase = Phase.InRoom
                prefs.addRecentClass(msg.code, msg.title)
                msg.participants.forEach { ensureAvatar(it.username, it.avatarUrl) }
                enterRoom()
            }
            is Incoming.Waiting -> {
                phase = Phase.Waiting
            }
            is Incoming.WaitingJoin -> {
                if (waitingPeers.none { it.id == msg.participant.id }) waitingPeers.add(msg.participant)
                ensureAvatar(msg.participant.username, msg.participant.avatarUrl)
            }
            is Incoming.Denied -> {
                notice = "ورود شما تایید نشد"
                doLeave()
            }
            is Incoming.Error -> {
                if (phase == Phase.InRoom) notice = msg.message else {
                    error = msg.message
                    phase = Phase.Error
                }
            }
            is Incoming.PeerJoined -> {
                if (participants.none { it.id == msg.participant.id }) participants.add(msg.participant)
                waitingPeers.removeAll { it.id == msg.participant.id }
                ensureAvatar(msg.participant.username, msg.participant.avatarUrl)
                // offer را تازه‌وارد می‌فرستد (مثل وب)؛ ما فقط جواب می‌دهیم.
            }
            is Incoming.PeerLeft -> {
                participants.removeAll { it.id == msg.id }
                rtc?.closePeer(msg.id)
                rtc?.closePeer("screen-${msg.id}")
            }
            is Incoming.PeerUpdated -> {
                updateParticipant(msg.participant)
                ensureAvatar(msg.participant.username, msg.participant.avatarUrl)
            }
            is Incoming.Offer -> {
                val key = if (msg.screen) "screen-${msg.from}" else msg.from
                val sdp = sdpFromJson(msg.sdp) ?: return
                rtc?.handleOffer(key, msg.from, sdp, msg.screen)
            }
            is Incoming.Answer -> {
                val key = if (msg.screen) "screen-${msg.from}" else msg.from
                val sdp = sdpFromJson(msg.sdp) ?: return
                rtc?.handleAnswer(key, sdp)
            }
            is Incoming.Ice -> {
                val key = if (msg.screen) "screen-${msg.from}" else msg.from
                val cand = iceFromJson(msg.candidate) ?: return
                rtc?.addIceCandidate(key, cand)
            }
            is Incoming.Chat -> chat.add(msg.msg)
            is Incoming.Media -> updateParticipant(msg.id) { it.copy(video = msg.video, audio = msg.audio) }
            is Incoming.Screen -> updateParticipant(msg.id) { it.copy(screen = msg.sharing) }
            is Incoming.Board -> {
                if (msg.from == myId) return // echo خودمان — ضربه را محلی رسم کرده‌ایم
                board.applyJson(msg.op)
            }
            is Incoming.BoardClear -> board.clear()
            is Incoming.Presenter -> {
                if (msg.allow) {
                    if (!presenters.contains(msg.id)) presenters.add(msg.id)
                } else presenters.remove(msg.id)
                refreshBoardPermission()
                if (msg.id == myId) {
                    notice = if (msg.allow) "معلم به تو اجازه‌ی نوشتن روی تخته داد ✏️" else "اجازه‌ی نوشتن روی تخته از تو گرفته شد"
                }
            }
            is Incoming.FileShared -> {
                if (files.none { it.url == msg.file.url }) files.add(msg.file)
                notice = "فایل جدید در کلاس به اشتراک گذاشته شد"
            }
            is Incoming.Quiz -> quiz = QuizState(msg.quiz.id, msg.quiz.question, msg.quiz.options, msg.quiz.mode)
            is Incoming.QuizAck -> notice = "پاسخت ثبت شد"
            is Incoming.QuizResults -> {
                val q = quiz
                if (q != null && q.id == msg.quizId) quiz = q.copy(counts = msg.counts, total = msg.total)
            }
            is Incoming.QuizReveal -> {
                val q = quiz
                if (q != null && q.id == msg.quizId) {
                    quiz = q.copy(revealedCorrect = msg.correct, counts = msg.counts, total = msg.total)
                }
            }
            is Incoming.QuizClose -> quiz = null
            is Incoming.Hand -> updateParticipant(msg.id) { it.copy(hand = msg.raised) }
            is Incoming.Reaction -> addFloatingReaction(msg.emoji, msg.name)
            is Incoming.Moved -> {
                myGroup = msg.group
                groupName = msg.groupName
                participants.clear()
                participants.addAll(msg.participants)
                remesh()
            }
            is Incoming.Groups -> {
                groups.clear()
                groups.addAll(msg.groups)
            }
            is Incoming.GroupsEnded -> {
                myGroup = "main"
                groupName = "کلاس اصلی"
                groups.clear()
                participants.clear()
                participants.addAll(msg.participants)
                remesh()
                notice = "همه به کلاس اصلی برگشتند"
            }
            is Incoming.Promoted -> {
                isViewer = false
                notice = "حالا می‌توانی ویدیو بفرستی"
                upgradeToVideo()
            }
            is Incoming.MutedAll -> {
                if (micOn) setMic(false)
                notice = "🔇 معلم همه را بی‌صدا کرد"
            }
            is Incoming.Removed -> {
                notice = "از کلاس حذف شدی"
                doLeave()
            }
            is Incoming.ClassEnded -> {
                notice = "کلاس به پایان رسید"
                doLeave()
            }
            is Incoming.Unknown -> { /* پیام ناشناخته — نادیده */ }
        }
    }

    private fun sdpFromJson(o: JSONObject): SessionDescription? {
        return try {
            val type = SessionDescription.Type.fromCanonicalForm(o.optString("type"))
            SessionDescription(type, o.optString("sdp"))
        } catch (e: Exception) {
            null
        }
    }

    private fun iceFromJson(o: JSONObject): IceCandidate? {
        return try {
            val sdpMid = if (o.has("sdpMid") && !o.isNull("sdpMid")) o.optString("sdpMid") else null
            IceCandidate(sdpMid, o.optInt("sdpMLineIndex"), o.optString("candidate"))
        } catch (e: Exception) {
            null
        }
    }

    private fun updateParticipant(p: Participant) {
        val idx = participants.indexOfFirst { it.id == p.id }
        if (idx >= 0) participants[idx] = p
    }

    private fun updateParticipant(id: String, transform: (Participant) -> Participant) {
        val idx = participants.indexOfFirst { it.id == id }
        if (idx >= 0) participants[idx] = transform(participants[idx])
    }

    private fun refreshBoardPermission() {
        board.canDraw = canDrawBoard
    }

    // ---------- ورود به اتاق و مش ----------

    private fun enterRoom() {
        refreshBoardPermission()
        // عکس خودم: اول نسخه‌ی محلی، بعد اگر روی سرور عکسی هست همان.
        myLocalAvatar = try {
            val f = File(appContext.filesDir, "avatar.jpg")
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        } catch (e: Exception) {
            null
        }
        ensureAvatar(myUsername, prefs.avatarUrl)
        // ورود به کلاس فقط سیگنالینگ است؛ رسانه جدا و دیرتر راه می‌افتد.
        sendMedia()
        meshToSameGroup()
        startMediaAsync()
    }

    private var mediaStarting = false

    /**
     * راه‌اندازی دوربین/میکروفن جدا از ورود به کلاس، در نخ جدا:
     * اگر موتور نیتیو WebRTC روی این گوشی خطا بدهد، کلاس (چت/تخته/آزمون/فایل)
     * سر جایش می‌ماند و فقط رسانه نداریم — به‌جای اینکه ساخت کلاس بپرد.
     */
    /** خطای راه‌اندازی رسانه را برای نمایش و گزارش ذخیره می‌کند. */
    private fun saveMediaFailure(e: Throwable?) {
        val short = if (e == null) {
            "علت نامشخص"
        } else {
            "${e.javaClass.simpleName}: ${e.message ?: "بدون پیام"}"
        }
        mediaFailure = short
        try {
            val detail = if (e == null) {
                short
            } else {
                "${e.javaClass.name}: ${e.message}\n" +
                    e.stackTrace.take(12).joinToString("\n") { "  at $it" }
            }
            File(appContext.filesDir, "media-last.txt").writeText(detail)
        } catch (ignored: Exception) {
        }
    }

    private fun startMediaAsync() {
        if (rtc != null || mediaStarting || resourcesDisposed) return
        mediaStarting = true
        scope.launch(Dispatchers.Default) {
            var client: RtcClient? = null
            var clientError: Throwable? = null
            try {
                client = RtcClient(appContext, rtcListener)
            } catch (e: Throwable) {
                // NoClassDefFoundError و بقیه‌ی Errorها هم اینجا گرفته می‌شوند؛
                // فقط لغو کوروتین را دوباره پرتاب می‌کنیم.
                if (e is CancellationException) throw e
                clientError = e
            }
            if (client == null) {
                saveMediaFailure(clientError)
                withContext(Dispatchers.Main) {
                    mediaStarting = false
                    notice = "موتور ویدیو روی این گوشی راه نیفتاد — چت و تخته کار می‌کنند"
                }
                return@launch
            }
            val rtcClient = client
            try {
                rtcClient.init()
                val camPermitted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                val micPermitted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                val media = rtcClient.startLocalCapture(wantVideo = !isViewer && camPermitted, wantAudio = micPermitted)
                withContext(Dispatchers.Main) {
                    if (resourcesDisposed) {
                        try {
                            rtcClient.dispose()
                        } catch (e: Exception) {
                        }
                        return@withContext
                    }
                    rtc = rtcClient
                    localVideoTrack = rtcClient.localVideoTrack
                    camOn = media.video
                    micOn = media.audio
                    mediaBlocked = !micPermitted && !camPermitted
                    mediaFailure = null
                    mediaStarting = false
                    if (!micPermitted && !camPermitted) {
                        notice = "دسترسی به میکروفن/دوربین داده نشد — بدون صدا و تصویر وارد شدی"
                    } else if (!camPermitted && !isViewer) {
                        notice = "دسترسی به دوربین داده نشد — فقط صدایت می‌رسد"
                    }
                    sendMedia()
                    meshToSameGroup()
                }
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                saveMediaFailure(e)
                try {
                    rtcClient.dispose()
                } catch (ignored: Exception) {
                }
                withContext(Dispatchers.Main) {
                    mediaStarting = false
                    notice = "ویدیو/صدا روی این گوشی راه نیفتاد — بدون رسانه وارد شدی"
                }
            }
        }
    }

    private fun meshToSameGroup() {
        for (p in sameGroupParticipants) {
            rtc?.makeOffer(p.id, p.id, false)
        }
    }

    /** مثل remesh() وب: همه‌ی PCها بسته و فقط با هم‌گروهی‌ها دوباره وصل می‌شویم. */
    private fun remesh() {
        rtc?.closeAllPeers()
        remoteVideoTracks.clear()
        screenVideoTrack = null
        screenSharerId = null
        meshToSameGroup()
    }

    /** ارتقای بیننده به ویدیو: ضبط دوربین + مذاکره‌ی دوباره با همه. */
    private fun upgradeToVideo() {
        val client = rtc
        if (client == null) {
            // موتور رسانه هنوز راه نیفتاده (یا راه نیفتاد) — دوباره تلاش کن.
            notice = "در حال روشن کردن دوربین…"
            startMediaAsync()
            return
        }
        if (!client.startVideoCapture()) {
            notice = "دوربین در دسترس نیست"
            return
        }
        localVideoTrack = client.localVideoTrack
        camOn = true
        sendMedia()
        client.addVideoTrackToPeers()
        for (p in sameGroupParticipants) {
            client.makeOffer(p.id, p.id, false)
        }
    }

    private fun sendMedia() {
        signaling?.send(SignalingMessages.media(video = camOn, audio = micOn))
    }

    // ---------- کنترل‌های خودم ----------

    /** مجوزهای رسانه که هنوز داده نشده‌اند (خالی = همه داده شده‌اند). */
    fun missingPermissions(): List<String> {
        val out = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) out += Manifest.permission.RECORD_AUDIO
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) out += Manifest.permission.CAMERA
        return out
    }

    /** رسانه را دوباره راه می‌اندازد — بعد از اینکه کاربر دسترسی داد. */
    fun retryMedia() {
        if (resourcesDisposed) return
        val client = rtc
        if (client == null) {
            startMediaAsync()
            return
        }
        scope.launch(Dispatchers.Default) {
            val camPermitted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            val micPermitted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            val media = try {
                client.startLocalCapture(
                    wantVideo = localVideoTrack == null && !isViewer && camPermitted,
                    wantAudio = client.localAudioTrack == null && micPermitted,
                )
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                saveMediaFailure(e)
                withContext(Dispatchers.Main) {
                    notice = "ویدیو/صدا روی این گوشی راه نیفتاد — بدون رسانه وارد شدی"
                }
                return@launch
            }
            withContext(Dispatchers.Main) {
                localVideoTrack = client.localVideoTrack
                if (media.video) camOn = true
                if (media.audio) micOn = true
                mediaBlocked = !micPermitted && !camPermitted
                if (media.video || media.audio) mediaFailure = null
                if (media.video) {
                    client.addVideoTrackToPeers()
                    meshToSameGroup()
                }
                if (media.audio) {
                    client.addAudioTrackToPeers()
                    meshToSameGroup()
                }
                sendMedia()
            }
        }
    }

    fun toggleMic() = setMic(!micOn)

    fun setMic(on: Boolean) {
        if (on) {
            val client = rtc
            if (client == null) {
                notice = "در حال راه‌اندازی دوباره‌ی رسانه…"
                retryMedia()
                return
            }
            if (client.localAudioTrack == null) {
                // ترک صدا ساخته نشده — یا مجوز نبوده یا ضبط راه نیفتاده؛ همین‌جا بساز.
                if (missingPermissions().contains(Manifest.permission.RECORD_AUDIO)) {
                    mediaBlocked = true
                    notice = "دسترسی به میکروفن داده نشده — از بالای صفحه دسترسی را بده"
                    return
                }
                val media = client.startLocalCapture(wantVideo = false, wantAudio = true)
                if (!media.audio) {
                    notice = "میکروفن در دسترس نیست"
                    return
                }
                micOn = true
                client.addAudioTrackToPeers()
                meshToSameGroup()
                sendMedia()
                return
            }
        }
        micOn = on
        rtc?.setMicEnabled(on)
        sendMedia()
    }

    fun toggleCam() = setCam(!camOn)

    fun setCam(on: Boolean) {
        if (isViewer) {
            notice = "تو بیننده‌ای — معلم باید تو را به ویدیو ارتقا دهد"
            return
        }
        if (on) {
            val client = rtc
            if (client == null) {
                notice = "در حال راه‌اندازی دوباره‌ی رسانه…"
                retryMedia()
                return
            }
            if (client.localVideoTrack == null) {
                if (missingPermissions().contains(Manifest.permission.CAMERA)) {
                    mediaBlocked = true
                    notice = "دسترسی به دوربین داده نشده — از بالای صفحه دسترسی را بده"
                    return
                }
                if (!client.startVideoCapture()) {
                    notice = "دوربین در دسترس نیست"
                    return
                }
                localVideoTrack = client.localVideoTrack
                camOn = true
                client.addVideoTrackToPeers()
                meshToSameGroup()
                sendMedia()
                return
            }
        }
        camOn = on
        rtc?.setCamEnabled(on)
        sendMedia()
    }

    fun switchCamera() {
        rtc?.switchCamera()
    }

    fun toggleHand() {
        handRaised = !handRaised
        signaling?.send(SignalingMessages.hand(handRaised))
    }

    fun sendReaction(emoji: String) {
        signaling?.send(SignalingMessages.reaction(emoji))
        addFloatingReaction(emoji, displayName)
    }

    private fun addFloatingReaction(emoji: String, name: String) {
        reactionCounter++
        floatingReactions.add(FloatingReaction(reactionCounter, emoji, name))
        if (floatingReactions.size > 8) floatingReactions.removeAt(0)
    }

    fun removeFloatingReaction(key: Long) {
        floatingReactions.removeAll { it.key == key }
    }

    fun sendChat(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        signaling?.send(SignalingMessages.chat(t))
    }

    // ---------- تخته ----------

    fun sendBoardOp(op: BoardOp) {
        signaling?.send(SignalingMessages.board(op.toJson()))
    }

    fun clearBoard() {
        board.clear()
        signaling?.send(SignalingMessages.boardClear())
    }

    // ---------- آزمون ----------

    fun createQuiz(question: String, options: List<String>, correct: Int?) {
        val mode = if (correct == null) "poll" else "quiz"
        signaling?.send(SignalingMessages.quizCreate(question, options, correct, mode))
    }

    fun answerQuiz(option: Int) {
        val q = quiz ?: return
        if (q.answered || q.revealedCorrect != null) return
        quiz = q.copy(answered = true, picked = option)
        signaling?.send(SignalingMessages.quizAnswer(q.id, option))
    }

    fun revealQuiz() {
        signaling?.send(SignalingMessages.quizReveal())
    }

    fun closeQuiz() {
        signaling?.send(SignalingMessages.quizClose())
    }

    // ---------- فایل ----------

    fun refreshFiles() {
        val codeNow = code ?: return
        scope.launch(Dispatchers.IO) {
            try {
                val req = Request.Builder().url("$httpBase/api/files/$codeNow").build()
                val resp = httpClient.newCall(req).execute()
                val json = JSONObject(resp.body?.string() ?: "")
                if (resp.isSuccessful) {
                    val list = mutableListOf<ClassFile>()
                    val arr = json.optJSONArray("files")
                    if (arr != null) for (i in 0 until arr.length()) {
                        list.add(SignalingMessages.classFileFromJson(arr.getJSONObject(i)))
                    }
                    withContext(Dispatchers.Main) {
                        files.clear()
                        files.addAll(list)
                    }
                }
            } catch (e: Exception) {
                // نادیده — لیست فایل‌ها حیاتی نیست
            }
        }
    }

    fun uploadFile(uri: Uri, fileName: String) {
        val codeNow = code ?: return
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw Exception("خواندن فایل ممکن نشد")
                if (bytes.size > 20 * 1024 * 1024) {
                    withContext(Dispatchers.Main) { notice = "فایل بزرگ‌تر از ۲۰ مگابایت است" }
                    return@launch
                }
                val req = Request.Builder()
                    .url("$httpBase/api/upload/$codeNow")
                    .header("x-filename", URLEncoder.encode(fileName, "UTF-8"))
                    .post(bytes.toRequestBody("application/octet-stream".toMediaType()))
                    .build()
                val resp = httpClient.newCall(req).execute()
                val json = JSONObject(resp.body?.string() ?: "")
                if (!resp.isSuccessful) throw Exception(json.optString("error", "آپلود ناموفق بود"))
                val file = SignalingMessages.classFileFromJson(json.getJSONObject("file"))
                withContext(Dispatchers.Main) {
                    if (files.none { it.url == file.url }) files.add(file)
                    signaling?.send(SignalingMessages.file(file.toJson()))
                    notice = "فایل در کلاس به اشتراک گذاشته شد"
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { notice = e.message ?: "آپلود ناموفق بود" }
            }
        }
    }

    fun fileUrl(file: ClassFile): String = httpBase + file.url

    fun attendanceUrl(): String = "$httpBase/api/attendance/${code ?: ""}"

    // ---------- مدیریت معلم ----------

    fun setPresenter(peerId: String, allow: Boolean) {
        signaling?.send(SignalingMessages.presenter(peerId, allow))
    }

    fun promote(peerId: String) {
        signaling?.send(SignalingMessages.promote(peerId))
    }

    fun removePeer(peerId: String) {
        signaling?.send(SignalingMessages.remove(peerId))
    }

    fun muteAll() {
        signaling?.send(SignalingMessages.muteAll())
        notice = "همه بی‌صدا شدند"
    }

    // ---------- گروه‌بندی ----------

    fun createGroupsAuto(count: Int) {
        val students = participants.filter { it.role == "student" }
        if (students.isEmpty()) {
            notice = "هنوز دانش‌آموزی وارد نشده است"
            return
        }
        val groups = List(count) { i -> "گروه ${i + 1}" to mutableListOf<String>() }
        students.forEachIndexed { idx, p -> groups[idx % count].second.add(p.id) }
        signaling?.send(SignalingMessages.breakoutCreate(groups.map { it.first to it.second.toList() }))
        notice = "گروه‌ها ساخته شدند"
    }

    fun createGroupsManual(assignments: Map<String, Int>, count: Int) {
        val groups = List(count) { i -> "گروه ${i + 1}" to mutableListOf<String>() }
        for ((peerId, groupIdx) in assignments) {
            if (groupIdx in 1..count) groups[groupIdx - 1].second.add(peerId)
        }
        if (groups.none { it.second.isNotEmpty() }) {
            notice = "اول چند دانش‌آموز را انتخاب کن"
            return
        }
        signaling?.send(SignalingMessages.breakoutCreate(groups.map { it.first to it.second.toList() }))
        notice = "گروه‌ها ساخته شدند"
    }

    fun visitGroup(group: String) {
        signaling?.send(SignalingMessages.visit(group))
    }

    fun endGroups() {
        signaling?.send(SignalingMessages.breakoutEnd())
    }

    // ---------- اتاق انتظار ----------

    fun admitPeer(peerId: String) {
        signaling?.send(SignalingMessages.admit(peerId))
        waitingPeers.removeAll { it.id == peerId }
    }

    fun denyPeer(peerId: String) {
        signaling?.send(SignalingMessages.deny(peerId))
        waitingPeers.removeAll { it.id == peerId }
    }

    fun setWaitingRoom(enabled: Boolean) {
        if (!isTeacher) return
        waitingRoomEnabled = enabled
        signaling?.send(SignalingMessages.waitingRoom(enabled))
        notice = if (enabled) "اتاق انتظار روشن شد" else "اتاق انتظار خاموش شد"
    }

    /** لغو انتظار پشت در و بازگشت به خانه. */
    fun cancelWaiting() {
        doLeave()
    }

    // ---------- آواتارهای سرور ----------

    /**
     * عکس یک هم‌کلاسی را از سرور می‌گیرد (یا از کش filesDir/avatars) و در
     * avatarBitmaps می‌گذارد؛ روی نخ پس‌زمینه، بدون اینکه UI قفل شود.
     * اگر کاربر عکسی ندارد (avatarUrl خالی) هیچ درخواستی نمی‌فرستد.
     */
    fun ensureAvatar(username: String?, avatarUrl: String?) {
        if (username.isNullOrBlank() || avatarUrl.isNullOrBlank()) return
        if (avatarBitmaps.containsKey(username)) return
        scope.launch(Dispatchers.IO) {
            var bmp: Bitmap? = null
            try {
                val dir = File(appContext.filesDir, "avatars").apply { mkdirs() }
                val cached = File(dir, "$username.jpg")
                if (cached.exists()) bmp = BitmapFactory.decodeFile(cached.absolutePath)
                if (bmp == null) {
                    val bytes = AuthApi(httpBase).fetchAvatarBytes(username)
                    if (bytes != null) {
                        try {
                            cached.writeBytes(bytes)
                        } catch (e: Exception) {
                        }
                        bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }
                }
            } catch (e: Exception) {
                bmp = null
            }
            if (bmp != null) {
                withContext(Dispatchers.Main) { avatarBitmaps[username] = bmp }
            }
        }
    }

    // ---------- تکالیف ----------

    fun loadAssignments() {
        val codeNow = code ?: return
        assignmentsLoading = true
        assignmentsError = null
        scope.launch(Dispatchers.IO) {
            try {
                val list = AuthApi(httpBase).listAssignments(codeNow)
                withContext(Dispatchers.Main) {
                    assignments.clear()
                    assignments.addAll(list)
                    assignmentsLoading = false
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    assignmentsLoading = false
                    assignmentsError = e.message ?: "گرفتن تکالیف ممکن نشد"
                }
            }
        }
    }

    fun createAssignment(title: String, description: String, deadline: Long?) {
        val codeNow = code ?: return
        val tk = token
        if (tk.isNullOrBlank()) {
            notice = "نشست معتبر نیست — دوباره وارد شو"
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                AuthApi(httpBase).createAssignment(tk, codeNow, title, description, deadline)
                withContext(Dispatchers.Main) {
                    notice = "تکلیف ساخته شد"
                    loadAssignments()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { notice = e.message ?: "ساختن تکلیف ممکن نشد" }
            }
        }
    }

    fun submitAssignment(assignmentId: String, text: String?, fileName: String?, fileDataBase64: String?, mime: String?) {
        val tk = token
        if (tk.isNullOrBlank()) {
            notice = "نشست معتبر نیست — دوباره وارد شو"
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                AuthApi(httpBase).submitAssignment(tk, assignmentId, text, fileName, fileDataBase64, mime)
                withContext(Dispatchers.Main) {
                    submittedByMe.add(assignmentId)
                    notice = "تکلیف ارسال شد"
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { notice = e.message ?: "ارسال تکلیف ممکن نشد" }
            }
        }
    }

    fun loadSubmissions(assignmentId: String) {
        val tk = token
        if (tk.isNullOrBlank()) return
        scope.launch(Dispatchers.IO) {
            try {
                val list = AuthApi(httpBase).listSubmissions(tk, assignmentId)
                withContext(Dispatchers.Main) { submissions[assignmentId] = list }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { notice = e.message ?: "گرفتن ارسال‌ها ممکن نشد" }
            }
        }
    }

    fun markSubmissionDone(assignmentId: String, username: String, done: Boolean) {
        val tk = token
        if (tk.isNullOrBlank()) return
        scope.launch(Dispatchers.IO) {
            try {
                val updated = AuthApi(httpBase).markSubmissionDone(tk, assignmentId, username, done)
                withContext(Dispatchers.Main) {
                    val list = submissions[assignmentId] ?: return@withContext
                    submissions[assignmentId] = list.map { if (it.username == username) updated else it }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { notice = e.message ?: "ثبت تیک ممکن نشد" }
            }
        }
    }

    /** دانلود فایل ارسال‌شده با DownloadManager به پوشه‌ی Downloads گوشی. */
    fun downloadSubmission(assignmentId: String, username: String, fileName: String) {
        val tk = token
        if (tk.isNullOrBlank()) {
            notice = "نشست معتبر نیست — دوباره وارد شو"
            return
        }
        try {
            val url = "$httpBase/api/assignments/$assignmentId/file/" +
                java.net.URLEncoder.encode(username, "UTF-8")
            val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: run { notice = "دانلود ممکن نشد"; return }
            val req = DownloadManager.Request(Uri.parse(url))
                .addRequestHeader("Authorization", "Bearer $tk")
                .setTitle(fileName)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            dm.enqueue(req)
            notice = "دانلود شروع شد — پوشه‌ی Downloads"
        } catch (e: Exception) {
            notice = "دانلود ممکن نشد"
        }
    }

    // ---------- زمان‌بندی کلاس ----------

    /** پیام خطای فرم زمان‌بندی (مثلاً وقتی زمان انتخاب نشده). */
    fun setScheduleError(msg: String?) {
        scheduleMessage = msg
    }

    /** ساختن کلاس زمان‌بندی‌شده — بعد از موفقیت scheduleDone می‌شود. */
    fun scheduleClass(title: String, startsAt: Long) {
        val tk = token
        if (tk.isNullOrBlank()) {
            scheduleMessage = "نشست معتبر نیست — دوباره وارد شو"
            return
        }
        scheduling = true
        scheduleMessage = null
        scope.launch(Dispatchers.IO) {
            try {
                val scheduled = AuthApi(httpBase).scheduleClass(tk, null, title, startsAt)
                withContext(Dispatchers.Main) {
                    scheduling = false
                    scheduleDone = true
                    scheduleMessage = "کلاس «${scheduled.title}» برای ${formatFaDateTime(scheduled.startsAt)} زمان‌بندی شد — کد ${scheduled.code ?: ""}"
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    scheduling = false
                    scheduleMessage = e.message ?: "زمان‌بندی ممکن نشد"
                }
            }
        }
    }

    // ---------- خروج و پایان کلاس ----------

    fun requestLeave() {
        showLeaveConfirm = true
    }

    fun requestEndClass() {
        showEndClassConfirm = true
    }

    fun confirmLeave() {
        showLeaveConfirm = false
        doLeave()
    }

    fun confirmEndClass() {
        showEndClassConfirm = false
        signaling?.send(SignalingMessages.endClass())
        // چتر نجات (مثل وب): اگر class-ended در ۱٫۵ ثانیه برنگشت، خودمان خارج شویم.
        scope.launch {
            delay(1500)
            if (!alreadyLeft) doLeave()
        }
    }

    private fun doLeave() {
        if (alreadyLeft) return
        alreadyLeft = true
        // اول برگرد خانه تا UI قفل نشود؛ آزادسازی WebRTC (توقف دوربین، بستن
        // PeerConnectionها، dispose فکتوری) ثانیه‌ها طول می‌کشد و اگر روی نخ
        // اصلی انجام شود ANR می‌دهد («Kelas-e Man isn't responding»).
        onLeave()
        disposeInBackground()
    }

    /** آزادسازی منابع روی نخ پس‌زمینه؛ فراخوانی از نخ اصلی امن است. */
    private fun disposeInBackground() {
        if (resourcesDisposed) return
        resourcesDisposed = true
        scope.launch(Dispatchers.Default) {
            disposeResourcesNow()
        }
    }

    private fun disposeResourcesNow() {
        try {
            signaling?.close()
        } catch (e: Exception) {
            // نادیده
        }
        signaling = null
        try {
            rtc?.dispose()
        } catch (e: Exception) {
            // نادیده
        }
        rtc = null
    }

    /** موقع خروج صفحه از ترکیب — امن برای فراخوانی چندباره. */
    fun dispose() {
        disposeInBackground()
    }
}
