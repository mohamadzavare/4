package com.remy.kelaseman

import org.json.JSONArray
import org.json.JSONObject

/**
 * مدل داده و ساخت/خواندن پیام‌های JSON پروتکل کلاسِ من.
 * این فایل هیچ وابستگی اندرویدی ندارد تا با کامپایلر JVM هم تست شود.
 * پروتکل دقیقاً همان چیزی است که سرور (kelasa-clone/server.js) و وب‌کلاینت
 * (public/app.js) می‌فهمند — تغییر در شکل پیام‌ها هم‌خوانی با وب را می‌شکند.
 */

data class Participant(
    val id: String,
    val name: String,
    val role: String, // teacher | student
    val video: Boolean,
    val audio: Boolean,
    val hand: Boolean,
    val group: String, // main یا g1..g8
    val isViewer: Boolean,
    val screen: Boolean,
    val authenticated: Boolean = false,
    val username: String? = null,
    val avatarUrl: String? = null,
)

data class ChatMessage(val id: String, val name: String, val text: String, val time: String)

data class ClassFile(val name: String, val url: String, val size: Long, val time: String) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("url", url)
        put("size", size)
        put("time", time)
    }
}

data class BreakoutGroup(val id: String, val name: String, val members: List<String>)

data class QuizInfo(val id: String, val question: String, val options: List<String>, val mode: String)

/** پیام‌های ورودی از سرور (بعد از JSON.parse). */
sealed interface Incoming {
    data class Created(val code: String, val id: String, val title: String) : Incoming
    data class Joined(
        val id: String,
        val code: String,
        val title: String,
        val role: String,
        val teacherId: String,
        val isViewer: Boolean,
        val participants: List<Participant>,
        val boardOps: List<JSONObject>,
        val files: List<ClassFile>,
        val groups: List<BreakoutGroup>,
        val presenters: List<String>,
        val quiz: QuizInfo?,
    ) : Incoming

    data class Error(val message: String) : Incoming
    data class PeerJoined(val participant: Participant) : Incoming
    data class PeerLeft(val id: String) : Incoming
    data class PeerUpdated(val participant: Participant) : Incoming
    data class Offer(val from: String, val sdp: JSONObject, val screen: Boolean) : Incoming
    data class Answer(val from: String, val sdp: JSONObject, val screen: Boolean) : Incoming
    data class Ice(val from: String, val candidate: JSONObject, val screen: Boolean) : Incoming
    data class Chat(val msg: ChatMessage) : Incoming
    data class Media(val id: String, val video: Boolean, val audio: Boolean) : Incoming
    data class Screen(val id: String, val sharing: Boolean) : Incoming
    data class Board(val op: JSONObject, val from: String?) : Incoming
    data object BoardClear : Incoming
    data class Presenter(val id: String, val allow: Boolean) : Incoming
    data class FileShared(val file: ClassFile) : Incoming
    data class Quiz(val quiz: QuizInfo) : Incoming
    data class QuizAck(val quizId: String) : Incoming
    data class QuizResults(val quizId: String, val counts: List<Int>, val total: Int) : Incoming
    data class QuizReveal(val quizId: String, val correct: Int?, val counts: List<Int>, val total: Int) : Incoming
    data object QuizClose : Incoming
    data class Hand(val id: String, val raised: Boolean) : Incoming
    data class Reaction(val id: String, val name: String, val emoji: String) : Incoming
    data class Moved(val group: String, val groupName: String, val participants: List<Participant>) : Incoming
    data class Groups(val groups: List<BreakoutGroup>) : Incoming
    data class GroupsEnded(val participants: List<Participant>) : Incoming
    data object Promoted : Incoming
    data object MutedAll : Incoming
    data object Removed : Incoming
    data object ClassEnded : Incoming
    /** ورود به اتاق انتظار: سرور به‌جای joined این را می‌فرستد. */
    data object Waiting : Incoming
    /** یک نفر پشت در اتاق انتظار است (فقط معلم می‌گیرد). */
    data class WaitingJoin(val participant: Participant) : Incoming
    /** معلم ورود را رد کرد. */
    data object Denied : Incoming
    data class Unknown(val type: String) : Incoming
}

object SignalingMessages {

    // ---------- ساخت پیام‌های خروجی ----------

    fun create(name: String, title: String, token: String?, waitingRoom: Boolean = false): JSONObject = JSONObject().apply {
        put("type", "create")
        put("name", name)
        put("title", title)
        if (!token.isNullOrBlank()) put("token", token)
        if (waitingRoom) put("waitingRoom", true)
    }

    fun join(code: String, name: String, token: String?): JSONObject = JSONObject().apply {
        put("type", "join")
        put("code", code.uppercase())
        put("name", name)
        if (!token.isNullOrBlank()) put("token", token)
    }

    /** شیء SDP به شکل وب: {type:'offer'|'answer', sdp:'...'} */
    fun sdpJson(type: String, sdp: String): JSONObject = JSONObject().apply {
        put("type", type)
        put("sdp", sdp)
    }

    /** شیء ICE به شکل وب: {candidate, sdpMid, sdpMLineIndex} */
    fun iceJson(candidate: String, sdpMid: String?, sdpMLineIndex: Int): JSONObject = JSONObject().apply {
        put("candidate", candidate)
        if (sdpMid != null) put("sdpMid", sdpMid)
        put("sdpMLineIndex", sdpMLineIndex)
    }

    fun offer(to: String, sdp: JSONObject, screen: Boolean = false): JSONObject = JSONObject().apply {
        put("type", "offer")
        put("to", to)
        put("sdp", sdp)
        if (screen) put("screen", true)
    }

    fun answer(to: String, sdp: JSONObject, screen: Boolean = false): JSONObject = JSONObject().apply {
        put("type", "answer")
        put("to", to)
        put("sdp", sdp)
        if (screen) put("screen", true)
    }

    fun ice(to: String, candidate: JSONObject, screen: Boolean = false): JSONObject = JSONObject().apply {
        put("type", "ice")
        put("to", to)
        put("candidate", candidate)
        if (screen) put("screen", true)
    }

    fun media(video: Boolean, audio: Boolean): JSONObject = JSONObject().apply {
        put("type", "media")
        put("video", video)
        put("audio", audio)
    }

    fun screen(sharing: Boolean): JSONObject = JSONObject().apply {
        put("type", "screen")
        put("sharing", sharing)
    }

    fun chat(text: String): JSONObject = JSONObject().apply {
        put("type", "chat")
        put("text", text)
    }

    fun board(op: JSONObject): JSONObject = JSONObject().apply {
        put("type", "board")
        put("op", op)
    }

    fun boardClear(): JSONObject = JSONObject().apply { put("type", "board-clear") }

    fun presenter(peerId: String, allow: Boolean): JSONObject = JSONObject().apply {
        put("type", "presenter")
        put("peerId", peerId)
        put("allow", allow)
    }

    fun file(file: JSONObject): JSONObject = JSONObject().apply {
        put("type", "file")
        put("file", file)
    }

    fun quizCreate(question: String, options: List<String>, correct: Int?, mode: String): JSONObject = JSONObject().apply {
        put("type", "quiz-create")
        put("question", question)
        put("options", JSONArray(options))
        if (correct != null) put("correct", correct)
        put("mode", mode)
    }

    fun quizAnswer(quizId: String, option: Int): JSONObject = JSONObject().apply {
        put("type", "quiz-answer")
        put("quizId", quizId)
        put("option", option)
    }

    fun quizReveal(): JSONObject = JSONObject().apply { put("type", "quiz-reveal") }

    fun quizClose(): JSONObject = JSONObject().apply { put("type", "quiz-close") }

    fun hand(raised: Boolean): JSONObject = JSONObject().apply {
        put("type", "hand")
        put("raised", raised)
    }

    fun reaction(emoji: String): JSONObject = JSONObject().apply {
        put("type", "reaction")
        put("emoji", emoji)
    }

    /** groups: لیست (نام گروه، شناسه‌ی اعضا) — سرور شناسه‌ی g1..g8 را خودش می‌سازد. */
    fun breakoutCreate(groups: List<Pair<String, List<String>>>): JSONObject = JSONObject().apply {
        put("type", "breakout-create")
        put("groups", JSONArray(groups.map { (name, members) ->
            JSONObject().apply {
                put("name", name)
                put("members", JSONArray(members))
            }
        }))
    }

    fun visit(group: String): JSONObject = JSONObject().apply {
        put("type", "visit")
        put("group", group)
    }

    fun breakoutEnd(): JSONObject = JSONObject().apply { put("type", "breakout-end") }

    fun promote(peerId: String): JSONObject = JSONObject().apply {
        put("type", "promote")
        put("peerId", peerId)
    }

    fun muteAll(): JSONObject = JSONObject().apply { put("type", "mute-all") }

    fun remove(peerId: String): JSONObject = JSONObject().apply {
        put("type", "remove")
        put("peerId", peerId)
    }

    fun endClass(): JSONObject = JSONObject().apply { put("type", "end-class") }

    /** تایید ورود کسی از اتاق انتظار (فقط معلم). */
    fun admit(peerId: String): JSONObject = JSONObject().apply {
        put("type", "admit")
        put("peerId", peerId)
    }

    /** رد ورود کسی از اتاق انتظار (فقط معلم). */
    fun deny(peerId: String): JSONObject = JSONObject().apply {
        put("type", "deny")
        put("peerId", peerId)
    }

    /** روشن/خاموش کردن اتاق انتظار در کلاس در حال برگزاری (فقط معلم). */
    fun waitingRoom(enabled: Boolean): JSONObject = JSONObject().apply {
        put("type", "waiting-room")
        put("enabled", enabled)
    }

    // ---------- خواندن پیام‌های ورودی ----------

    fun participantFromJson(o: JSONObject): Participant = Participant(
        id = o.optString("id"),
        name = o.optString("name"),
        role = o.optString("role"),
        video = o.optBoolean("video"),
        audio = o.optBoolean("audio"),
        hand = o.optBoolean("hand"),
        group = o.optString("group", "main"),
        isViewer = o.optBoolean("isViewer"),
        screen = o.optBoolean("screen"),
        authenticated = o.optBoolean("authenticated"),
        username = if (o.isNull("username")) null else o.optString("username").takeIf { it.isNotEmpty() },
        avatarUrl = if (o.isNull("avatarUrl")) null else o.optString("avatarUrl").takeIf { it.isNotEmpty() },
    )

    fun classFileFromJson(o: JSONObject): ClassFile = ClassFile(
        name = o.optString("name"),
        url = o.optString("url"),
        size = o.optLong("size"),
        time = o.optString("time"),
    )

    fun groupFromJson(o: JSONObject): BreakoutGroup {
        val members = mutableListOf<String>()
        val arr = o.optJSONArray("members")
        if (arr != null) for (i in 0 until arr.length()) members.add(arr.optString(i))
        return BreakoutGroup(id = o.optString("id"), name = o.optString("name"), members = members)
    }

    fun quizFromJson(o: JSONObject): QuizInfo {
        val options = mutableListOf<String>()
        val arr = o.optJSONArray("options")
        if (arr != null) for (i in 0 until arr.length()) options.add(arr.optString(i))
        return QuizInfo(
            id = o.optString("id"),
            question = o.optString("question"),
            options = options,
            mode = o.optString("mode", "quiz"),
        )
    }

    private fun participantsFromJson(arr: JSONArray?): List<Participant> {
        val out = mutableListOf<Participant>()
        if (arr != null) for (i in 0 until arr.length()) out.add(participantFromJson(arr.getJSONObject(i)))
        return out
    }

    private fun countsFromJson(arr: JSONArray?): List<Int> {
        val out = mutableListOf<Int>()
        if (arr != null) for (i in 0 until arr.length()) out.add(arr.optInt(i))
        return out
    }

    /** متن خام پیام سرور را به یک Incoming تبدیل می‌کند؛ پیام ناشناخته → Unknown، خراب → null. */
    fun parse(raw: String): Incoming? {
        val o = try {
            JSONObject(raw)
        } catch (e: Exception) {
            return null
        }
        // هر شاخه‌ی getJSONObject ممکن است روی پیام ناقص JSONException بدهد؛
        // پیام خراب باید نادیده گرفته شود، نه اینکه روی نخ OkHttp برنامه را بکشد.
        return try {
            when (val type = o.optString("type")) {
            "created" -> Incoming.Created(
                code = o.optString("code"),
                id = o.optString("id"),
                title = o.optString("title"),
            )
            "joined" -> {
                val boardOps = mutableListOf<JSONObject>()
                val opsArr = o.optJSONArray("boardOps")
                if (opsArr != null) for (i in 0 until opsArr.length()) boardOps.add(opsArr.getJSONObject(i))
                val files = mutableListOf<ClassFile>()
                val filesArr = o.optJSONArray("files")
                if (filesArr != null) for (i in 0 until filesArr.length()) files.add(classFileFromJson(filesArr.getJSONObject(i)))
                val groups = mutableListOf<BreakoutGroup>()
                val groupsArr = o.optJSONArray("groups")
                if (groupsArr != null) for (i in 0 until groupsArr.length()) groups.add(groupFromJson(groupsArr.getJSONObject(i)))
                val presenters = mutableListOf<String>()
                val presArr = o.optJSONArray("presenters")
                if (presArr != null) for (i in 0 until presArr.length()) presenters.add(presArr.optString(i))
                val quizObj = if (o.isNull("quiz")) null else o.optJSONObject("quiz")
                Incoming.Joined(
                    id = o.optString("id"),
                    code = o.optString("code"),
                    title = o.optString("title"),
                    role = o.optString("role"),
                    teacherId = o.optString("teacherId"),
                    isViewer = o.optBoolean("isViewer"),
                    participants = participantsFromJson(o.optJSONArray("participants")),
                    boardOps = boardOps,
                    files = files,
                    groups = groups,
                    presenters = presenters,
                    quiz = quizObj?.let { quizFromJson(it) },
                )
            }
            "error" -> Incoming.Error(o.optString("message"))
            "peer-joined" -> Incoming.PeerJoined(participantFromJson(o.getJSONObject("participant")))
            "peer-left" -> Incoming.PeerLeft(o.optString("id"))
            "peer-updated" -> Incoming.PeerUpdated(participantFromJson(o.getJSONObject("participant")))
            "offer" -> Incoming.Offer(from = o.optString("from"), sdp = o.getJSONObject("sdp"), screen = o.optBoolean("screen"))
            "answer" -> Incoming.Answer(from = o.optString("from"), sdp = o.getJSONObject("sdp"), screen = o.optBoolean("screen"))
            "ice" -> Incoming.Ice(from = o.optString("from"), candidate = o.getJSONObject("candidate"), screen = o.optBoolean("screen"))
            "chat" -> Incoming.Chat(ChatMessage(id = o.optString("id"), name = o.optString("name"), text = o.optString("text"), time = o.optString("time")))
            "media" -> Incoming.Media(id = o.optString("id"), video = o.optBoolean("video"), audio = o.optBoolean("audio"))
            "screen" -> Incoming.Screen(id = o.optString("id"), sharing = o.optBoolean("sharing"))
            "board" -> Incoming.Board(op = o.getJSONObject("op"), from = o.optString("from").takeIf { it.isNotEmpty() })
            "board-clear" -> Incoming.BoardClear
            "presenter" -> Incoming.Presenter(id = o.optString("id"), allow = o.optBoolean("allow"))
            "file" -> Incoming.FileShared(classFileFromJson(o.getJSONObject("file")))
            "quiz" -> Incoming.Quiz(quizFromJson(o.getJSONObject("quiz")))
            "quiz-ack" -> Incoming.QuizAck(o.optString("quizId"))
            "quiz-results" -> Incoming.QuizResults(o.optString("quizId"), countsFromJson(o.optJSONArray("counts")), o.optInt("total"))
            "quiz-reveal" -> Incoming.QuizReveal(
                quizId = o.optString("quizId"),
                correct = if (o.isNull("correct")) null else o.optInt("correct"),
                counts = countsFromJson(o.optJSONArray("counts")),
                total = o.optInt("total"),
            )
            "quiz-close" -> Incoming.QuizClose
            "hand" -> Incoming.Hand(id = o.optString("id"), raised = o.optBoolean("raised"))
            "reaction" -> Incoming.Reaction(id = o.optString("id"), name = o.optString("name"), emoji = o.optString("emoji"))
            "moved" -> Incoming.Moved(
                group = o.optString("group"),
                groupName = o.optString("groupName"),
                participants = participantsFromJson(o.optJSONArray("participants")),
            )
            "groups" -> {
                val groups = mutableListOf<BreakoutGroup>()
                val arr = o.optJSONArray("groups")
                if (arr != null) for (i in 0 until arr.length()) groups.add(groupFromJson(arr.getJSONObject(i)))
                Incoming.Groups(groups)
            }
            "groups-ended" -> Incoming.GroupsEnded(participantsFromJson(o.optJSONArray("participants")))
            "promoted" -> Incoming.Promoted
            "muted-all" -> Incoming.MutedAll
            "removed" -> Incoming.Removed
            "class-ended" -> Incoming.ClassEnded
            "waiting" -> Incoming.Waiting
            "waiting-join" -> Incoming.WaitingJoin(participantFromJson(o.getJSONObject("peer")))
            "denied" -> Incoming.Denied
            else -> Incoming.Unknown(type)
            }
        } catch (e: Exception) {
            null
        }
    }
}
