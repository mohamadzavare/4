package com.remy.kelaseman

import org.json.JSONObject

/**
 * تست واحد پیام‌های JSON پروتکل (SignalingMessages) — بدون اندروید، روی JVM.
 * اجرا با کامپایلر kotlinc (بخش Verification در README-fa.md را ببین).
 * فقط main دارد تا با `java` مستقیم اجرا شود؛ بدون JUnit.
 */
fun main() {
    var passed = 0
    var failed = 0
    fun check(name: String, cond: Boolean) {
        if (cond) {
            passed++
            println("  ✓ $name")
        } else {
            failed++
            println("  ✗ $name")
        }
    }

    // ---------- ساخت پیام‌های خروجی ----------
    val create = SignalingMessages.create("معلم", "ریاضی هشتم", "tok123")
    check("create: نوع و فیلدها", create.getString("type") == "create" && create.getString("name") == "معلم" && create.getString("title") == "ریاضی هشتم" && create.getString("token") == "tok123")
    val createNoToken = SignalingMessages.create("معلم", "کلاس", null)
    check("create بدون توکن: فیلد token ندارد", !createNoToken.has("token"))

    val join = SignalingMessages.join("abc123", "دانش‌آموز", null)
    check("join: کد بزرگ می‌شود", join.getString("code") == "ABC123" && join.getString("type") == "join")

    val sdp = SignalingMessages.sdpJson("offer", "v=0\r\nfake")
    check("sdp: {type, sdp}", sdp.getString("type") == "offer" && sdp.getString("sdp").startsWith("v=0"))
    val ice = SignalingMessages.iceJson("candidate:1 1 udp 1 1.2.3.4 5000 typ host", "0", 0)
    check("ice: {candidate, sdpMid, sdpMLineIndex}", ice.getString("candidate").startsWith("candidate:") && ice.getString("sdpMid") == "0" && ice.getInt("sdpMLineIndex") == 0)

    val offer = SignalingMessages.offer("peer1", sdp, screen = false)
    check("offer: to و sdp، بدون screen", offer.getString("to") == "peer1" && offer.getJSONObject("sdp").getString("type") == "offer" && !offer.has("screen"))
    val offerScreen = SignalingMessages.offer("peer1", sdp, screen = true)
    check("offer اشتراک صفحه: screen=true", offerScreen.optBoolean("screen"))
    val answer = SignalingMessages.answer("peer1", SignalingMessages.sdpJson("answer", "v=0\r\nans"))
    check("answer", answer.getString("type") == "answer")
    val iceMsg = SignalingMessages.ice("peer1", ice)
    check("ice message", iceMsg.getString("type") == "ice" && iceMsg.getJSONObject("candidate").getString("candidate").startsWith("candidate:"))

    check("media", SignalingMessages.media(true, false).let { it.getString("type") == "media" && it.getBoolean("video") && !it.getBoolean("audio") })
    check("chat", SignalingMessages.chat("سلام").let { it.getString("type") == "chat" && it.getString("text") == "سلام" })
    check("hand", SignalingMessages.hand(true).getBoolean("raised"))
    check("reaction", SignalingMessages.reaction("👍").getString("emoji") == "👍")
    check("board-clear", SignalingMessages.boardClear().getString("type") == "board-clear")
    check("presenter", SignalingMessages.presenter("p1", true).let { it.getString("peerId") == "p1" && it.getBoolean("allow") })
    check("mute-all", SignalingMessages.muteAll().getString("type") == "mute-all")
    check("remove", SignalingMessages.remove("p1").getString("peerId") == "p1")
    check("end-class", SignalingMessages.endClass().getString("type") == "end-class")
    check("visit", SignalingMessages.visit("g2").getString("group") == "g2")
    check("breakout-end", SignalingMessages.breakoutEnd().getString("type") == "breakout-end")
    check("promote", SignalingMessages.promote("p1").getString("peerId") == "p1")

    val quizQ = SignalingMessages.quizCreate("۲+۲؟", listOf("۳", "۴"), 1, "quiz")
    check("quiz-create با پاسخ درست", quizQ.getString("question") == "۲+۲؟" && quizQ.getJSONArray("options").length() == 2 && quizQ.getInt("correct") == 1 && quizQ.getString("mode") == "quiz")
    val poll = SignalingMessages.quizCreate("نظرسنجی؟", listOf("الف", "ب"), null, "poll")
    check("quiz-create نظرسنجی: correct ندارد", !poll.has("correct") && poll.getString("mode") == "poll")
    check("quiz-answer", SignalingMessages.quizAnswer("q1", 2).let { it.getString("quizId") == "q1" && it.getInt("option") == 2 })
    check("quiz-reveal/close", SignalingMessages.quizReveal().getString("type") == "quiz-reveal" && SignalingMessages.quizClose().getString("type") == "quiz-close")

    val breakout = SignalingMessages.breakoutCreate(listOf("گروه ۱" to listOf("s1", "s2"), "گروه ۲" to listOf("s3")))
    check("breakout-create: دو گروه با اعضا", breakout.getJSONArray("groups").length() == 2 && breakout.getJSONArray("groups").getJSONObject(0).getJSONArray("members").length() == 2)

    val strokeOp = JSONObject().apply {
        put("kind", "stroke")
        put("tool", "pen")
        put("color", "#e11d48")
        put("size", 4)
        put("pts", org.json.JSONArray(listOf(org.json.JSONArray(listOf(0.1, 0.1)), org.json.JSONArray(listOf(0.2, 0.2)))))
    }
    val boardMsg = SignalingMessages.board(strokeOp)
    check("board: op دست‌نخورده می‌ماند", boardMsg.getJSONObject("op").getString("kind") == "stroke" && boardMsg.getJSONObject("op").getJSONArray("pts").length() == 2)

    // ---------- خواندن پیام‌های ورودی ----------
    val created = SignalingMessages.parse("""{"type":"created","code":"ABCDEF","id":"t1","title":"ریاضی"}""")
    check("parse created", created is Incoming.Created && (created as Incoming.Created).code == "ABCDEF" && created.id == "t1")

    val joinedRaw = """{"type":"joined","id":"s1","code":"ABCDEF","title":"ریاضی","role":"student","teacherId":"t1","isViewer":false,
      "participants":[{"id":"t1","name":"معلم","role":"teacher","video":true,"audio":true,"hand":false,"group":"main","isViewer":false,"screen":false,"authenticated":true,"username":"teacher"}],
      "boardOps":[{"kind":"stroke","tool":"pen","color":"#e11d48","size":4,"pts":[[0.1,0.1],[0.2,0.2]]}],
      "files":[{"name":"جزوه.pdf","url":"/uploads/x.pdf","size":1234,"time":"۱۲:۰۰"}],
      "groups":[],"presenters":["t1"],"quiz":{"id":"q1","question":"۲+۲؟","options":["۳","۴"],"mode":"quiz"}}"""
    val joined = SignalingMessages.parse(joinedRaw)
    check("parse joined: فیلدهای اصلی", joined is Incoming.Joined && (joined as Incoming.Joined).let { it.code == "ABCDEF" && it.teacherId == "t1" && !it.isViewer })
    check("parse joined: شرکت‌کننده + احراز هویت", (joined as Incoming.Joined).participants.size == 1 && joined.participants[0].authenticated && joined.participants[0].username == "teacher")
    check("parse joined: boardOps و files", joined.boardOps.size == 1 && joined.boardOps[0].getString("kind") == "stroke" && joined.files.size == 1 && joined.files[0].name == "جزوه.pdf")
    check("parse joined: presenters و quiz", joined.presenters == listOf("t1") && joined.quiz?.question == "۲+۲؟" && joined.quiz?.options?.size == 2)

    val joinedNoQuiz = SignalingMessages.parse("""{"type":"joined","id":"s1","code":"ABCDEF","title":"ریاضی","role":"student","teacherId":"t1","isViewer":true,"participants":[],"boardOps":[],"files":[],"groups":[],"presenters":[],"quiz":null}""")
    check("parse joined بدون quiz و بیننده", joinedNoQuiz is Incoming.Joined && (joinedNoQuiz as Incoming.Joined).isViewer && joinedNoQuiz.quiz == null)

    check("parse error", SignalingMessages.parse("""{"type":"error","message":"کلاسی با این کد پیدا نشد"}""") is Incoming.Error)
    check("parse peer-joined", SignalingMessages.parse("""{"type":"peer-joined","participant":{"id":"s2","name":"علی","role":"student","video":false,"audio":true,"hand":false,"group":"main","isViewer":false,"screen":false}}""") is Incoming.PeerJoined)
    check("parse peer-left", (SignalingMessages.parse("""{"type":"peer-left","id":"s2"}""") as? Incoming.PeerLeft)?.id == "s2")
    check("parse peer-updated", SignalingMessages.parse("""{"type":"peer-updated","participant":{"id":"s2","name":"علی","role":"student","video":false,"audio":true,"hand":true,"group":"g1","isViewer":false,"screen":false}}""") is Incoming.PeerUpdated)

    val offerIn = SignalingMessages.parse("""{"type":"offer","from":"s1","sdp":{"type":"offer","sdp":"v=0"},"screen":true}""")
    check("parse offer با screen", offerIn is Incoming.Offer && (offerIn as Incoming.Offer).screen && offerIn.sdp.getString("type") == "offer")
    val answerIn = SignalingMessages.parse("""{"type":"answer","from":"t1","sdp":{"type":"answer","sdp":"v=0"}}""")
    check("parse answer بدون screen", answerIn is Incoming.Answer && !(answerIn as Incoming.Answer).screen)
    val iceIn = SignalingMessages.parse("""{"type":"ice","from":"s1","candidate":{"candidate":"candidate:1","sdpMid":"0","sdpMLineIndex":0}}""")
    check("parse ice", iceIn is Incoming.Ice && (iceIn as Incoming.Ice).candidate.getString("candidate") == "candidate:1")

    check("parse chat", (SignalingMessages.parse("""{"type":"chat","id":"s1","name":"علی","text":"سلام","time":"۱۲:۰۱"}""") as? Incoming.Chat)?.msg?.text == "سلام")
    check("parse media", (SignalingMessages.parse("""{"type":"media","id":"s1","video":true,"audio":false}""") as? Incoming.Media)?.let { it.video && !it.audio } == true)
    check("parse screen", (SignalingMessages.parse("""{"type":"screen","id":"s1","sharing":true}""") as? Incoming.Screen)?.sharing == true)
    check("parse board", (SignalingMessages.parse("""{"type":"board","op":{"kind":"shape","tool":"rect","color":"#111","size":3,"x1":0.1,"y1":0.1,"x2":0.5,"y2":0.5},"from":"t1"}""") as? Incoming.Board)?.op?.getString("kind") == "shape")
    check("parse board-clear", SignalingMessages.parse("""{"type":"board-clear"}""") is Incoming.BoardClear)
    check("parse presenter", (SignalingMessages.parse("""{"type":"presenter","id":"s1","allow":true}""") as? Incoming.Presenter)?.allow == true)
    check("parse file", (SignalingMessages.parse("""{"type":"file","file":{"name":"a.pdf","url":"/uploads/a.pdf","size":10,"time":"۱۲:۰۰"}}""") as? Incoming.FileShared)?.file?.url == "/uploads/a.pdf")
    check("parse quiz", (SignalingMessages.parse("""{"type":"quiz","quiz":{"id":"q1","question":"؟","options":["الف","ب"],"mode":"poll"}}""") as? Incoming.Quiz)?.quiz?.mode == "poll")
    check("parse quiz-ack", (SignalingMessages.parse("""{"type":"quiz-ack","quizId":"q1"}""") as? Incoming.QuizAck)?.quizId == "q1")
    check("parse quiz-results", (SignalingMessages.parse("""{"type":"quiz-results","quizId":"q1","counts":[1,2],"total":3}""") as? Incoming.QuizResults)?.let { it.counts == listOf(1, 2) && it.total == 3 } == true)
    check("parse quiz-reveal با correct=null", (SignalingMessages.parse("""{"type":"quiz-reveal","quizId":"q1","correct":null,"counts":[0,3],"total":3}""") as? Incoming.QuizReveal)?.correct == null)
    check("parse quiz-reveal با correct", (SignalingMessages.parse("""{"type":"quiz-reveal","quizId":"q1","correct":1,"counts":[0,3],"total":3}""") as? Incoming.QuizReveal)?.correct == 1)
    check("parse quiz-close", SignalingMessages.parse("""{"type":"quiz-close"}""") is Incoming.QuizClose)
    check("parse hand", (SignalingMessages.parse("""{"type":"hand","id":"s1","raised":true}""") as? Incoming.Hand)?.raised == true)
    check("parse reaction", (SignalingMessages.parse("""{"type":"reaction","id":"s1","name":"علی","emoji":"👏"}""") as? Incoming.Reaction)?.emoji == "👏")
    val moved = SignalingMessages.parse("""{"type":"moved","group":"g1","groupName":"گروه ۱","participants":[{"id":"s1","name":"علی","role":"student","video":false,"audio":true,"hand":false,"group":"g1","isViewer":false,"screen":false}]}""")
    check("parse moved", moved is Incoming.Moved && (moved as Incoming.Moved).group == "g1" && moved.participants.size == 1)
    check("parse groups", (SignalingMessages.parse("""{"type":"groups","groups":[{"id":"g1","name":"گروه ۱","members":["s1"]}]}""") as? Incoming.Groups)?.groups?.firstOrNull()?.members == listOf("s1"))
    check("parse groups-ended", SignalingMessages.parse("""{"type":"groups-ended","participants":[]}""") is Incoming.GroupsEnded)
    check("parse promoted", SignalingMessages.parse("""{"type":"promoted"}""") is Incoming.Promoted)
    check("parse muted-all", SignalingMessages.parse("""{"type":"muted-all"}""") is Incoming.MutedAll)
    check("parse removed", SignalingMessages.parse("""{"type":"removed"}""") is Incoming.Removed)
    check("parse class-ended", SignalingMessages.parse("""{"type":"class-ended"}""") is Incoming.ClassEnded)
    check("parse ناشناخته → Unknown", SignalingMessages.parse("""{"type":"something-new"}""") is Incoming.Unknown)
    check("parse خراب → null", SignalingMessages.parse("this is not json") == null)

    // ---------- رفت‌وبرگشت: ساخت → متن → خواندن ----------
    val builtOffer = SignalingMessages.offer("peer9", SignalingMessages.sdpJson("offer", "v=0\r\nx"), screen = true)
    val parsedOffer = SignalingMessages.parse(builtOffer.toString())
    check(
        "round-trip offer",
        parsedOffer is Incoming.Offer && (parsedOffer as Incoming.Offer).screen &&
            parsedOffer.sdp.getString("sdp") == "v=0\r\nx",
    )
    val builtQuiz = SignalingMessages.quizCreate("سؤال؟", listOf("۱", "۲", "۳"), 0, "quiz")
    check("round-trip quiz-create شکل درست دارد", builtQuiz.getString("type") == "quiz-create" && builtQuiz.getInt("correct") == 0)

    println("\nنتیجه: $passed موفق، $failed ناموفق")
    if (failed > 0) kotlin.system.exitProcess(1)
}
