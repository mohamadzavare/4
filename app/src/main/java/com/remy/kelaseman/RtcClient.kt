package com.remy.kelaseman

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * لایه‌ی WebRTC نیتیو — مش PeerConnection به‌ازای هر هم‌کلاسی.
 * دقیقاً همان منطق وب‌کلاینت (public/app.js) را پیاده می‌کند:
 * یک PeerConnection جدا به‌ازای هر هم‌گروهی، و یک PeerConnection جدا
 * با کلید 'screen-<id>' برای دریافت اشتراک صفحه‌ی همان هم‌کلاسی.
 * STUN گوگل + STUN/TURN عمومی OpenRelay (رایگان) — TURN برای وقتی است که
 * STUN به‌تنهایی از NAT سخت رد نمی‌شود و ویدیوی بعضی هم‌کلاسی‌ها وصل نمی‌شود.
 * OpenRelay سرویس عمومی و رایگان است؛ اگر روزی قطع شد، فقط همین‌جا عوض می‌شود.
 *
 * همه‌ی فراخوانی‌های listener روی نخ اصلی انجام می‌شود.
 */
class RtcClient(
    private val appContext: Context,
    private val listener: Listener,
) {
    interface Listener {
        /** کاندید ICE محلی آماده شد — باید با پیام ice به همتا فرستاده شود. */
        fun onIceCandidate(peerKey: String, candidate: IceCandidate)
        /** offer محلی ساخته شد — باید با پیام offer فرستاده شود. */
        fun onLocalOffer(peerKey: String, sdp: SessionDescription)
        /** answer محلی ساخته شد — باید با پیام answer فرستاده شود. */
        fun onLocalAnswer(peerKey: String, sdp: SessionDescription)
        /** ترک ویدیوی دوردست رسید (یا قطع شد → null). */
        fun onRemoteVideo(peerId: String, track: VideoTrack?)
        /** ترک اشتراک صفحه‌ی دوردست رسید (یا قطع شد → null). */
        fun onRemoteScreen(peerId: String, track: VideoTrack?)
        /** دوربین جلو/عقب عوض شد (برای آینه‌ای کردن تصویر محلی). */
        fun onCameraFacingChanged(isFront: Boolean)
        /** وضعیت اتصال ICE یک همتا عوض شد — برای تشخیص و گزارش. */
        fun onIceState(peerKey: String, state: PeerConnection.IceConnectionState)
    }

    companion object {
        const val STREAM_ID = "kelasa-stream"
        const val VIDEO_TRACK_ID = "local-video"
        const val AUDIO_TRACK_ID = "local-audio"
        private const val STUN_URL = "stun:stun.l.google.com:19302"
        // TURN عمومی و رایگان OpenRelay — برای NATهایی که STUN ازشان رد نمی‌شود.
        private const val OPENRELAY_STUN = "stun:openrelay.metered.ca:80"
        private val OPENRELAY_TURN_URLS = listOf(
            "turn:openrelay.metered.ca:80",
            "turn:openrelay.metered.ca:443",
            "turn:openrelay.metered.ca:443?transport=tcp",
        )
        private const val OPENRELAY_USERNAME = "openrelayproject"
        private const val OPENRELAY_CREDENTIAL = "openrelayproject"
        private var factoryInitialized = false
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    // EGL ممکن است روی بعضی گوشی‌ها راه نیفتد؛ به‌جای کرش، بدون ویدیو ادامه می‌دهیم
    // (کاشی‌ها در آن صورت آواتار نشان می‌دهند).
    private val eglBase: EglBase? = try {
        EglBase.create()
    } catch (e: Throwable) {
        null
    }
    val eglContext: EglBase.Context? get() = eglBase?.eglBaseContext

    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private val pcs = mutableMapOf<String, PeerConnection>() // کلید: peerId یا screen-peerId
    private val remoteVideoTracks = mutableMapOf<String, VideoTrack>()
    private val remoteScreenTracks = mutableMapOf<String, VideoTrack>()
    // کاندیدهای ICE که پیش از setRemoteDescription رسیدند — WebRTC آن‌ها را رد می‌کند،
    // پس نگهشان می‌داریم تا بعد از ست شدن remoteDescription اضافه‌شان کنیم.
    private val pendingIce = mutableMapOf<String, MutableList<IceCandidate>>()
    private val remoteDescSet = mutableSetOf<String>()

    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    var localVideoTrack: VideoTrack? = null
        private set
    var localAudioTrack: AudioTrack? = null
        private set
    var isFrontCamera: Boolean = true
        private set
    var capturingVideo: Boolean = false
        private set

    private val rtcConfig: PeerConnection.RTCConfiguration by lazy {
        PeerConnection.RTCConfiguration(
            listOf(
                PeerConnection.IceServer.builder(STUN_URL).createIceServer(),
                PeerConnection.IceServer.builder(OPENRELAY_STUN).createIceServer(),
                PeerConnection.IceServer.builder(OPENRELAY_TURN_URLS)
                    .setUsername(OPENRELAY_USERNAME)
                    .setPassword(OPENRELAY_CREDENTIAL)
                    .createIceServer(),
            ),
        ).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
    }

    /** نتیجه‌ی شروع ضبط محلی: واقعاً ویدیو/صدا داریم یا نه. */
    data class LocalMedia(val video: Boolean, val audio: Boolean)

    fun init() {
        if (!factoryInitialized) {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .createInitializationOptions(),
            )
            factoryInitialized = true
        }
        // ماژول صدا روی بعضی گوشی‌ها ساخته نمی‌شود؛ در آن صورت کارخانه را بدون
        // ماژول صوتی می‌سازیم تا ویدیو دست‌کم کار کند (به‌جای اینکه همه‌چیز بمیرد).
        val adm = try {
            JavaAudioDeviceModule.builder(appContext)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()
        } catch (e: Throwable) {
            null
        }
        audioDeviceModule = adm
        factory = if (adm != null) {
            PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .createPeerConnectionFactory()
        } else {
            PeerConnectionFactory.builder().createPeerConnectionFactory()
        }
    }

    /**
     * ضبط محلی را شروع می‌کند. اگر مجوز دوربین/میکروفن نباشد یا دوربین در دسترس
     * نباشد، همان بخش جا می‌ماند و بقیه ادامه پیدا می‌کند (مثل وب‌کلاینت).
     */
    fun startLocalCapture(wantVideo: Boolean, wantAudio: Boolean): LocalMedia {
        var videoOk = false
        var audioOk = false
        if (wantAudio) {
            try {
                val source = factory?.createAudioSource(MediaConstraints())
                audioSource = source
                localAudioTrack = source?.let { factory?.createAudioTrack(AUDIO_TRACK_ID, it) }
                audioOk = localAudioTrack != null
            } catch (e: Exception) {
                audioOk = false
            }
        }
        if (wantVideo) {
            videoOk = startVideoCapture()
        }
        return LocalMedia(video = videoOk, audio = audioOk)
    }

    /** فقط دوربین را روشن می‌کند (برای ارتقای بیننده به ویدیو). */
    fun startVideoCapture(): Boolean {
        if (capturingVideo && localVideoTrack != null) return true
        try {
            val enumerator = Camera2Enumerator(appContext)
            val front = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            val back = enumerator.deviceNames.firstOrNull { enumerator.isBackFacing(it) }
            val device = front ?: back ?: return false
            isFrontCamera = device == front
            val capturer = enumerator.createCapturer(device, object : CameraVideoCapturer.CameraEventsHandler {
                override fun onCameraError(errorDescription: String) {}
                override fun onCameraDisconnected() {}
                override fun onCameraFreezed(freezeDescription: String) {}
                override fun onCameraOpening(cameraName: String) {}
                override fun onFirstFrameAvailable() {}
                override fun onCameraClosed() {}
            })
            val source = factory?.createVideoSource(false) ?: return false
            val egl = eglBase ?: return false
            val helper = SurfaceTextureHelper.create("KelasaCapture", egl.eglBaseContext)
            capturer.initialize(helper, appContext, source.capturerObserver)
            capturer.startCapture(640, 360, 30)
            videoCapturer = capturer
            videoSource = source
            surfaceTextureHelper = helper
            localVideoTrack = factory?.createVideoTrack(VIDEO_TRACK_ID, source)
            capturingVideo = localVideoTrack != null
            return capturingVideo
        } catch (e: Exception) {
            return false
        }
    }

    fun setMicEnabled(on: Boolean) {
        localAudioTrack?.setEnabled(on)
    }

    fun setCamEnabled(on: Boolean) {
        localVideoTrack?.setEnabled(on)
    }

    fun switchCamera() {
        val capturer = videoCapturer as? CameraVideoCapturer ?: return
        capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                isFrontCamera = isFront
                mainHandler.post { listener.onCameraFacingChanged(isFront) }
            }

            override fun onCameraSwitchError(errorDescription: String) {}
        })
    }

    /** ترک ویدیوی محلی را به PCهای موجود اضافه می‌کند (بعد از ارتقای بیننده). */
    fun addVideoTrackToPeers() {
        val track = localVideoTrack ?: return
        for ((key, pc) in pcs) {
            if (key.startsWith("screen-")) continue
            val already = pc.senders.any { it.track() == track }
            if (!already) {
                try {
                    pc.addTrack(track, listOf(STREAM_ID))
                } catch (e: Exception) {
                    // نادیده
                }
            }
        }
    }

    /** ترک صدای محلی را به PCهای موجود اضافه می‌کند (وقتی میکروفن دیر روشن می‌شود). */
    fun addAudioTrackToPeers() {
        val track = localAudioTrack ?: return
        for ((key, pc) in pcs) {
            if (key.startsWith("screen-")) continue
            val already = pc.senders.any { it.track() == track }
            if (!already) {
                try {
                    pc.addTrack(track, listOf(STREAM_ID))
                } catch (e: Exception) {
                    // نادیده
                }
            }
        }
    }

    // ---------- مش ----------

    private fun getOrCreatePc(peerKey: String, peerId: String, isScreen: Boolean): PeerConnection? {
        pcs[peerKey]?.let { return it }
        val pc = factory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
                mainHandler.post { listener.onIceState(peerKey, state) }
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {}
            override fun onIceCandidate(candidate: IceCandidate) {
                mainHandler.post { listener.onIceCandidate(peerKey, candidate) }
            }

            override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) {}
            override fun onAddStream(stream: MediaStream) {}
            override fun onRemoveStream(stream: MediaStream) {}
            override fun onDataChannel(dc: DataChannel) {}
            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: RtpReceiver, streams: Array<MediaStream>) {
                val stream = streams.firstOrNull() ?: return
                val video = stream.videoTracks.firstOrNull() ?: return
                // صدای دوردست را ماژول صوتی خودش پخش می‌کند؛ اینجا فقط ویدیو را نگه می‌داریم.
                mainHandler.post {
                    if (isScreen) {
                        remoteScreenTracks[peerId] = video
                        listener.onRemoteScreen(peerId, video)
                    } else {
                        remoteVideoTracks[peerId] = video
                        listener.onRemoteVideo(peerId, video)
                    }
                }
            }
        }) ?: return null
        // ترک‌های محلی فقط روی PC دوربین اضافه می‌شوند؛ PC اشتراک صفحه فقط گیرنده است.
        if (!isScreen) {
            localAudioTrack?.let { pc.addTrack(it, listOf(STREAM_ID)) }
            localVideoTrack?.let { pc.addTrack(it, listOf(STREAM_ID)) }
        }
        pcs[peerKey] = pc
        return pc
    }

    private fun sdpObserver(onCreate: ((SessionDescription) -> Unit)?, onSet: (() -> Unit)?): SdpObserver =
        object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription) {
                onCreate?.invoke(desc)
            }

            override fun onSetSuccess() {
                onSet?.invoke()
            }

            override fun onCreateFailure(error: String) {}
            override fun onSetFailure(error: String) {}
        }

    /** offer می‌سازد و می‌فرستد (نتیجه با onLocalOffer برمی‌گردد). */
    fun makeOffer(peerKey: String, peerId: String, isScreen: Boolean = false) {
        val pc = getOrCreatePc(peerKey, peerId, isScreen) ?: return
        pc.createOffer(sdpObserver(onCreate = { offer ->
            pc.setLocalDescription(sdpObserver(onCreate = null, onSet = {
                mainHandler.post { listener.onLocalOffer(peerKey, pc.localDescription) }
            }), offer)
        }, onSet = null), MediaConstraints())
    }

    /** offer ورودی را جواب می‌دهد (نتیجه با onLocalAnswer برمی‌گردد). */
    fun handleOffer(peerKey: String, peerId: String, sdp: SessionDescription, isScreen: Boolean = false) {
        val pc = getOrCreatePc(peerKey, peerId, isScreen) ?: return
        pc.setRemoteDescription(sdpObserver(onCreate = null, onSet = {
            remoteDescSet.add(peerKey)
            drainPendingIce(peerKey)
            pc.createAnswer(sdpObserver(onCreate = { answer ->
                pc.setLocalDescription(sdpObserver(onCreate = null, onSet = {
                    mainHandler.post { listener.onLocalAnswer(peerKey, pc.localDescription) }
                }), answer)
            }, onSet = null), MediaConstraints())
        }), sdp)
    }

    fun handleAnswer(peerKey: String, sdp: SessionDescription) {
        pcs[peerKey]?.setRemoteDescription(sdpObserver(onCreate = null, onSet = {
            remoteDescSet.add(peerKey)
            drainPendingIce(peerKey)
        }), sdp)
    }

    fun addIceCandidate(peerKey: String, candidate: IceCandidate) {
        val pc = pcs[peerKey]
        if (pc != null && remoteDescSet.contains(peerKey)) {
            try {
                pc.addIceCandidate(candidate)
            } catch (e: Exception) {
                // کاندید دیررسیده — نادیده
            }
        } else {
            // remoteDescription هنوز ست نشده؛ کاندید را نگه می‌داریم تا بعداً اضافه شود.
            pendingIce.getOrPut(peerKey) { mutableListOf() }.add(candidate)
        }
    }

    private fun drainPendingIce(peerKey: String) {
        val pc = pcs[peerKey] ?: return
        val list = pendingIce.remove(peerKey) ?: return
        for (candidate in list) {
            try {
                pc.addIceCandidate(candidate)
            } catch (e: Exception) {
                // نادیده
            }
        }
    }

    fun closePeer(peerKey: String) {
        pendingIce.remove(peerKey)
        remoteDescSet.remove(peerKey)
        val pc = pcs.remove(peerKey) ?: return
        try {
            pc.close()
        } catch (e: Exception) {
            // نادیده
        }
        if (peerKey.startsWith("screen-")) {
            val peerId = peerKey.removePrefix("screen-")
            if (remoteScreenTracks.remove(peerId) != null) {
                mainHandler.post { listener.onRemoteScreen(peerId, null) }
            }
        } else {
            if (remoteVideoTracks.remove(peerKey) != null) {
                mainHandler.post { listener.onRemoteVideo(peerKey, null) }
            }
        }
    }

    fun closeAllPeers() {
        pcs.keys.toList().forEach { closePeer(it) }
    }

    fun dispose() {
        closeAllPeers()
        try {
            videoCapturer?.stopCapture()
        } catch (e: Exception) {
            // نادیده
        }
        try {
            videoCapturer?.dispose()
        } catch (e: Exception) {
            // نادیده
        }
        surfaceTextureHelper?.dispose()
        videoSource?.dispose()
        audioSource?.dispose()
        localVideoTrack = null
        localAudioTrack = null
        try {
            factory?.dispose()
        } catch (e: Exception) {
            // نادیده
        }
        factory = null
        try {
            audioDeviceModule?.release()
        } catch (e: Exception) {
            // نادیده
        }
        audioDeviceModule = null
        try {
            eglBase?.release()
        } catch (e: Exception) {
            // نادیده
        }
    }
}
