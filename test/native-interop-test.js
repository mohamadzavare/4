// تست هم‌خوانی (interop) کلاینت نیتیو اندروید با سرور کلاسِ من
// اجرا از ریشه‌ی پروژه‌ی اندروید:
//   NODE_PATH=/home/hatch/workspace/kelasa-clone/node_modules node test/native-interop-test.js
// این اسکریپت دقیقاً همان پیام‌های JSONای را می‌فرستد که SignalingClient.kt
// و ClassSession.kt می‌فرستند، و همان پیام‌هایی را انتظار دارد که آن‌ها می‌خوانند.
// سرور را خودش روی پورت 18099 بالا می‌آورد؛ هیچ فایلی در kelasa-clone نمی‌سازد
// (بدون احراز هویت و بدون آپلود واقعی فایل).
'use strict';

const { spawn } = require('child_process');
const http = require('http');
const WebSocket = require('ws');

const PORT = 18099;
const BASE = `http://localhost:${PORT}`;
const KELASA_CLONE = '/home/hatch/workspace/kelasa-clone';
let passed = 0;
let failed = 0;
function check(name, cond) {
  if (cond) { passed++; console.log(`  ✓ ${name}`); }
  else { failed++; console.log(`  ✗ ${name}`); }
}
function sleep(ms) { return new Promise((r) => setTimeout(r, ms)); }

function httpReq(method, path) {
  return new Promise((resolve, reject) => {
    const req = http.request(BASE + path, { method }, (res) => {
      const chunks = [];
      res.on('data', (c) => chunks.push(c));
      res.on('end', () => resolve({ status: res.statusCode, body: Buffer.concat(chunks).toString('utf8') }));
    });
    req.on('error', reject);
    req.end();
  });
}

class Client {
  constructor() {
    this.ws = new WebSocket(`ws://localhost:${PORT}`);
    this.queue = [];
    this.waiters = [];
    this.ws.on('message', (raw) => {
      let msg;
      try { msg = JSON.parse(raw.toString()); } catch { return; }
      this.queue.push(msg);
      this.waiters = this.waiters.filter((w) => {
        if (w.pred(msg)) { w.resolve(msg); return false; }
        return true;
      });
    });
  }
  ready() { return new Promise((res, rej) => { this.ws.on('open', res); this.ws.on('error', rej); }); }
  send(obj) { this.ws.send(JSON.stringify(obj)); }
  waitFor(pred, timeout = 5000) {
    const found = this.queue.find(pred);
    if (found) return Promise.resolve(found);
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error('timeout waiting for message')), timeout);
      this.waiters.push({ pred, resolve: (m) => { clearTimeout(timer); resolve(m); } });
    });
  }
  close() { try { this.ws.close(); } catch { /* ignore */ } }
}

async function waitServerUp() {
  for (let i = 0; i < 30; i++) {
    try {
      const r = await httpReq('GET', '/health');
      if (r.status === 200) return;
    } catch { /* not up yet */ }
    await sleep(300);
  }
  throw new Error('server did not start');
}

(async () => {
  const server = spawn('node', ['server.js'], { cwd: KELASA_CLONE, env: { ...process.env, PORT: String(PORT) }, stdio: 'ignore' });
  try {
    await waitServerUp();
    console.log('— تست هم‌خوانی کلاینت نیتیو اندروید —');

    // ۱) معلم کلاس می‌سازد — همان پیام SignalingMessages.create
    const teacher = new Client();
    await teacher.ready();
    teacher.send({ type: 'create', name: 'معلم', title: 'ریاضی هشتم' });
    const created = await teacher.waitFor((m) => m.type === 'created');
    check('ساخت کلاس (create → created)', !!created.code && created.code.length === 6 && !!created.id);
    const code = created.code;
    const teacherId = created.id;
    teacher.send({ type: 'media', video: true, audio: true });

    // ۲) دانش‌آموز وارد می‌شود — همان پیام SignalingMessages.join
    const student = new Client();
    await student.ready();
    student.send({ type: 'join', code, name: 'دانش‌آموز یک' });
    const joined = await student.waitFor((m) => m.type === 'joined');
    check('ورود دانش‌آموز (join → joined)', joined.code === code && joined.role === 'student' && joined.isViewer === false);
    check('joined شامل معلم و لیست‌های خالی است', joined.participants.some((p) => p.id === teacherId) && Array.isArray(joined.boardOps) && Array.isArray(joined.files));
    const studentId = joined.id;
    const peerJoined = await teacher.waitFor((m) => m.type === 'peer-joined');
    check('معلم از ورود دانش‌آموز باخبر شد', peerJoined.participant.id === studentId);
    student.send({ type: 'media', video: true, audio: true });

    // ۳) سیگنالینگ مش — offer/answer/ICE با شکل واقعی SDP (مثل RtcClient)
    student.send({ type: 'offer', to: teacherId, sdp: { type: 'offer', sdp: 'v=0\r\nfake-offer' } });
    const offer = await teacher.waitFor((m) => m.type === 'offer');
    check('offer دانش‌آموز به معلم رسید', offer.from === studentId && offer.sdp.type === 'offer' && offer.sdp.sdp.startsWith('v=0'));
    teacher.send({ type: 'answer', to: studentId, sdp: { type: 'answer', sdp: 'v=0\r\nfake-answer' } });
    const answer = await student.waitFor((m) => m.type === 'answer');
    check('answer معلم به دانش‌آموز رسید', answer.from === teacherId && answer.sdp.type === 'answer');
    student.send({ type: 'ice', to: teacherId, candidate: { candidate: 'candidate:1 1 udp 1 1.2.3.4 5000 typ host', sdpMid: '0', sdpMLineIndex: 0 } });
    const ice = await teacher.waitFor((m) => m.type === 'ice');
    check('ICE با sdpMid و sdpMLineIndex رسید', ice.from === studentId && ice.candidate.sdpMid === '0' && ice.candidate.sdpMLineIndex === 0);

    // ۳-ب) سیگنالینگ اشتراک صفحه — PC جدا با screen:true (مثل RtcClient)
    student.send({ type: 'offer', to: teacherId, sdp: { type: 'offer', sdp: 'v=0\r\nscreen-offer' }, screen: true });
    const screenOffer = await teacher.waitFor((m) => m.type === 'offer' && m.screen === true);
    check('offer اشتراک صفحه (screen:true) رسید', screenOffer.from === studentId);
    teacher.send({ type: 'answer', to: studentId, sdp: { type: 'answer', sdp: 'v=0\r\nscreen-answer' }, screen: true });
    const screenAnswer = await student.waitFor((m) => m.type === 'answer' && m.screen === true);
    check('answer اشترак صفحه (screen:true) رسید', screenAnswer.from === teacherId);
    teacher.send({ type: 'screen', sharing: true });
    const screenMsg = await student.waitFor((m) => m.type === 'screen');
    check('وضعیت اشتراک صفحه پخش شد', screenMsg.id === teacherId && screenMsg.sharing === true);

    // ۴) چت و وضعیت رسانه
    student.send({ type: 'chat', text: 'سلام استاد' });
    const chat = await teacher.waitFor((m) => m.type === 'chat');
    check('چت رسید', chat.text === 'سلام استاد' && chat.name === 'دانش‌آموز یک' && !!chat.time);
    const mediaMsg = await teacher.waitFor((m) => m.type === 'media' && m.id === studentId);
    check('وضعیت رسانه‌ی دانش‌آموز پخش شد', mediaMsg.video === true && mediaMsg.audio === true);

    // ۵) تخته — سه نوع op وب، و همگام‌سازی تازه‌وارد
    const stroke = { kind: 'stroke', tool: 'pen', color: '#e11d48', size: 4, pts: [[0.1, 0.1], [0.2, 0.2]] };
    teacher.send({ type: 'board', op: stroke });
    const boardMsg = await student.waitFor((m) => m.type === 'board');
    check('ضربه‌ی قلم به دانش‌آموز رسید', boardMsg.op.kind === 'stroke' && boardMsg.op.pts.length === 2);
    teacher.send({ type: 'board', op: { kind: 'shape', tool: 'rect', color: '#1d4ed8', size: 3, x1: 0.1, y1: 0.1, x2: 0.5, y2: 0.4 } });
    await student.waitFor((m) => m.type === 'board' && m.op.kind === 'shape');
    teacher.send({ type: 'board', op: { kind: 'text', color: '#111827', size: 16, x: 0.3, y: 0.3, text: 'سلام' } });
    await student.waitFor((m) => m.type === 'board' && m.op.kind === 'text');
    check('shape و text تخته هم رسیدند', true);
    const late = new Client();
    await late.ready();
    late.send({ type: 'join', code, name: 'دیرآمده' });
    const lateJoined = await late.waitFor((m) => m.type === 'joined');
    check('تازه‌وارد هر سه op تخته را گرفت', lateJoined.boardOps.length === 3);
    late.close();

    // ۶) ارائه‌دهنده، دست و واکنش
    teacher.send({ type: 'presenter', peerId: studentId, allow: true });
    const presenterMsg = await student.waitFor((m) => m.type === 'presenter');
    check('اعطای ارائه‌دهنده', presenterMsg.id === studentId && presenterMsg.allow === true);
    student.send({ type: 'hand', raised: true });
    const hand = await teacher.waitFor((m) => m.type === 'hand');
    check('دست بلند کردن', hand.id === studentId && hand.raised === true);
    student.send({ type: 'reaction', emoji: '👏' });
    const reaction = await teacher.waitFor((m) => m.type === 'reaction');
    check('واکنش رسید', reaction.emoji === '👏' && reaction.name === 'دانش‌آموز یک');

    // ۷) فایل — اعلام لینک فایل از راه ws (مثل بعد از آپلود در ClassSession)
    const file = { name: 'جزوه.pdf', url: '/uploads/ABCDEF_1_جزوه.pdf', size: 1234, time: '۱۲:۰۰' };
    teacher.send({ type: 'file', file });
    const fileMsg = await student.waitFor((m) => m.type === 'file');
    check('اعلان فایل به دانش‌آموز رسید', fileMsg.file.name === 'جزوه.pdf');
    const late2 = new Client();
    await late2.ready();
    late2.send({ type: 'join', code, name: 'دیرآمده ۲' });
    const late2Joined = await late2.waitFor((m) => m.type === 'joined');
    check('تازه‌وارد لیست فایل‌ها را گرفت', late2Joined.files.length === 1 && late2Joined.files[0].url === file.url);
    late2.close();

    // ۸) آزمون کامل
    teacher.send({ type: 'quiz-create', question: '۲+۲ چند است؟', options: ['۳', '۴', '۵'], correct: 1, mode: 'quiz' });
    const quiz = await student.waitFor((m) => m.type === 'quiz');
    check('سؤال آزمون رسید و correct لو نرفت', quiz.quiz.question.includes('۲+۲') && !('correct' in quiz.quiz));
    student.send({ type: 'quiz-answer', quizId: quiz.quiz.id, option: 1 });
    const results = await teacher.waitFor((m) => m.type === 'quiz-results');
    check('نتیجه‌ی زنده به معلم رسید', results.counts[1] === 1 && results.total === 1);
    const ack = await student.waitFor((m) => m.type === 'quiz-ack');
    check('تأیید پاسخ (quiz-ack)', ack.quizId === quiz.quiz.id);
    teacher.send({ type: 'quiz-reveal' });
    const reveal = await student.waitFor((m) => m.type === 'quiz-reveal');
    check('نمایش پاسخ درست', reveal.correct === 1 && reveal.counts[1] === 1);
    teacher.send({ type: 'quiz-close' });
    await student.waitFor((m) => m.type === 'quiz-close');
    check('بستن آزمون', true);

    // ۹) گروه‌بندی — جابه‌جایی، ایزوله‌ی چت، سرکشی، بازگشت
    teacher.send({ type: 'breakout-create', groups: [{ name: 'گروه ۱', members: [studentId] }] });
    const moved = await student.waitFor((m) => m.type === 'moved');
    check('دانش‌آموز به گروه منتقل شد', moved.group === 'g1' && moved.groupName === 'گروه ۱');
    const groupsMsg = await teacher.waitFor((m) => m.type === 'groups');
    check('لیست گروه‌ها اعلام شد', groupsMsg.groups.length === 1 && groupsMsg.groups[0].members.includes(studentId));
    teacher.send({ type: 'chat', text: 'این را نباید ببیند' });
    await sleep(400);
    const leaked = student.queue.some((m) => m.type === 'chat' && m.text === 'این را نباید ببیند');
    check('چت کلاس اصلی به گروه جدا نرسید', !leaked);
    // معلم به گروه سر می‌زند (visit)
    teacher.send({ type: 'visit', group: 'g1' });
    const visitMoved = await teacher.waitFor((m) => m.type === 'moved' && m.group === 'g1');
    check('سرکشی معلم به گروه (visit → moved)', !!visitMoved);
    teacher.send({ type: 'visit', group: 'main' });
    await teacher.waitFor((m) => m.type === 'moved' && m.group === 'main');
    check('بازگشت معلم به کلاس اصلی', true);
    teacher.send({ type: 'breakout-end' });
    const ended = await student.waitFor((m) => m.type === 'groups-ended');
    check('بازگشت همه به کلاس اصلی', !!ended);

    // ۱۰) سقف ۸ ویدیو + ارتقا (promote)
    const extra = [];
    for (let i = 0; i < 6; i++) {
      const c = new Client();
      await c.ready();
      c.send({ type: 'join', code, name: `دانش‌آموز ${i + 2}` });
      const j = await c.waitFor((m) => m.type === 'joined');
      check(`ورود نفر ${i + 3} (ویدیو آزاد)`, j.isViewer === false);
      c.send({ type: 'media', video: true, audio: true });
      extra.push(c);
    }
    const ninth = new Client();
    await ninth.ready();
    ninth.send({ type: 'join', code, name: 'نفر نهم' });
    const ninthJoined = await ninth.waitFor((m) => m.type === 'joined');
    check('نفر نهم بیننده شد (سقف ۸ ویدیو)', ninthJoined.isViewer === true);
    const ninthId = ninthJoined.id;
    ninth.send({ type: 'media', video: false, audio: true }); // بیننده فقط صدا
    // برای ارتقا باید یک جای ویدیو خالی شود (سقف ۸ پر است) — یک نفر می‌رود
    extra[0].close();
    await sleep(500);
    teacher.send({ type: 'promote', peerId: ninthId });
    const promoted = await ninth.waitFor((m) => m.type === 'promoted');
    check('ارتقای بیننده به ویدیو (promoted)', !!promoted);
    const peerUpdated = await teacher.waitFor((m) => m.type === 'peer-updated' && m.participant.id === ninthId);
    check('peer-updated بعد از ارتقا', peerUpdated.participant.isViewer === false);
    ninth.close();
    extra.forEach((c) => c.close());

    // ۱۱) بی‌صدا کردن همه + حضور و غیاب + وضعیت اتاق
    teacher.send({ type: 'mute-all' });
    const muted = await student.waitFor((m) => m.type === 'muted-all');
    check('mute-all به دانش‌آموز رسید', !!muted);
    student.close();
    await sleep(500);
    const att = await httpReq('GET', `/api/attendance/${code}`);
    check('گزارش حضور و غیاب CSV', att.status === 200 && att.body.includes('دانش‌آموز یک') && att.body.includes('معلم'));
    const apiRoom = await httpReq('GET', `/api/rooms/${code}`);
    check('API وضعیت اتاق', apiRoom.status === 200 && JSON.parse(apiRoom.body).ok === true);

    // ۱۲) پایان کلاس — class-ended باید به معلم و دانش‌آموز هر دو برسد
    const teacher2 = new Client();
    await teacher2.ready();
    teacher2.send({ type: 'create', name: 'معلم ۲', title: 'کلاس تست پایان' });
    const created2 = await teacher2.waitFor((m) => m.type === 'created');
    const student2 = new Client();
    await student2.ready();
    student2.send({ type: 'join', code: created2.code, name: 'دانش‌آموز ۲' });
    await student2.waitFor((m) => m.type === 'joined');
    teacher2.send({ type: 'end-class' });
    const endedTeacher = await teacher2.waitFor((m) => m.type === 'class-ended');
    const endedStudent = await student2.waitFor((m) => m.type === 'class-ended');
    check('پایان کلاس به معلم هم رسید', !!endedTeacher);
    check('پایان کلاس به دانش‌آموز رسید', !!endedStudent);
    teacher2.close();
    student2.close();

    // ۱۳) کد اشتباه
    const stranger = new Client();
    await stranger.ready();
    stranger.send({ type: 'join', code: 'ZZZZZZ', name: 'غریبه' });
    const err = await stranger.waitFor((m) => m.type === 'error');
    check('کد اشتباه رد شد', /پیدا نشد/.test(err.message));
    stranger.close();

    teacher.close();
    console.log(`\nنتیجه: ${passed} موفق، ${failed} ناموفق`);
    process.exitCode = failed ? 1 : 0;
  } catch (e) {
    console.error('خطای تست:', e.message);
    process.exitCode = 1;
  } finally {
    server.kill();
    await sleep(300);
  }
})();
