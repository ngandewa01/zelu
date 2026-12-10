// Story video for the Play listing: an animated 40-second film, 1080x1920, built from the store screens.
// It records a page of CSS animations with Playwright, then converts the recording to MP4 with ffmpeg.
//   node docs/store/make-story-video.mjs
// Needs: Node with the playwright package, Chromium, and ffmpeg on PATH.
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { execFileSync } from 'node:child_process';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const { chromium } = require('playwright');

const HERE = path.dirname(new URL(import.meta.url).pathname);
const SCREENS = path.join(HERE, 'screens');
const ICON = path.join(HERE, 'icon-512.png');
const VIDEO_DIR = path.join(HERE, 'video');
const OUT = path.join(VIDEO_DIR, 'zelu-story-1080x1920.mp4');
const DURATION_S = 40;

const png = (p) => 'data:image/png;base64,' + fs.readFileSync(p).toString('base64');

// Each scene: its start time, length, headline, screen, and the overlays that pop in.
// `fit`: 'cover' fills the phone (full-height captures); 'top' keeps natural width for shorter or older crops.
const SCENES = [
  { start: 0,    len: 4.5, head: ['Every rupee', 'sends a text.'] },
  { start: 4.5,  len: 5,   head: ['Zelu reads them.', 'On your phone.'], screen: 'home', fit: 'cover',
    pop: { text: '₹50,204 spent this month', at: 1.8, pos: 'bottom' } },
  { start: 9.5,  len: 5,   head: ['See where', 'the money went.'], screen: 'spend', fit: 'cover',
    pop: { text: 'Rent ₹22,000 · 44% of spend', at: 1.8, pos: 'bottom' } },
  { start: 14.5, len: 5,   head: ['Spot your', 'habits.'], screen: 'patterns', fit: 'top',
    pop: { text: 'Thursdays are your heaviest day', at: 1.8, pos: 'bottom' } },
  { start: 19.5, len: 5,   head: ['Never miss', 'a bill.'], screen: 'dues', fit: 'top',
    toast: { text: 'ICICI CC 1291 · due 2 Dec · ₹18,430', at: 1.6 } },
  { start: 24.5, len: 5,   head: ['Every account and card,', 'in one place.'], screen: 'balances', fit: 'cover',
    pop: { text: 'HDFC ≈ ₹1,41,225 estimated', at: 1.8, pos: 'bottom' } },
  { start: 29.5, len: 5,   head: ['Private', 'by design.'], screen: 'privacy', fit: 'top', checks: ['No internet', 'No ads', 'No login'] },
  { start: 34.5, len: 5.5, end: true },
];

function sceneHtml(s, images) {
  const style = `--s:${s.start}s;--d:${s.len}s`;
  if (s.end) {
    return `<section class="sc end" style="${style}">
      <img class="mark" src="${images.icon}">
      <div class="word">Zelu</div>
      <div class="sub">Expense Tracker</div>
      <div class="tag">Your bank SMS,<br><span>sorted. Privately.</span></div>
      <div class="pills"><div>No internet</div><div>No ads</div><div>No login</div></div>
    </section>`;
  }
  let body = '';
  if (s.screen) {
    const img = images[s.screen];
    const imgStyle = s.fit === 'cover'
      ? 'width:100%;height:100%;object-fit:cover;object-position:top center'
      : 'width:100%;height:auto';
    body += `<div class="phone"><div class="scr"><img src="${img}" style="${imgStyle}"></div></div>`;
  }
  if (s.pop) body += `<div class="chip ${s.pop.pos === 'bottom' ? 'low' : ''}" style="--p:calc(${s.start}s + ${s.pop.at}s)">${s.pop.text}</div>`;
  if (s.toast) body += `<div class="toast" style="--p:calc(${s.start}s + ${s.toast.at}s)">${s.toast.text}</div>`;
  if (s.checks) body += `<div class="checks">${s.checks.map((c, i) => `<div style="--p:calc(${s.start}s + ${1.2 + i * 0.6}s)"><b>✓</b> ${c}</div>`).join('')}</div>`;
  if (s.bubbles) body += s.bubbles;
  return `<section class="sc" style="${style}">
    <div class="head"><span>${s.head[0]}</span><br><span class="acc">${s.head[1]}</span></div>
    ${body}
  </section>`;
}

const bubbles = [
  { t: 'HDFC: Rs 1,240 debited at SWIGGY', x: 110, y: 1040, dl: 0.3, rot: -3 },
  { t: 'ICICI card: Rs 2,349 spent at AMAZON', x: 170, y: 1190, dl: 0.9, rot: 2 },
  { t: 'UPI: Rs 180 paid to OLA', x: 120, y: 1340, dl: 1.5, rot: -2 },
].map((b) => `<div class="sms-w" style="left:${b.x}px;top:${b.y}px;--g:3.2s">
  <div class="sms" style="--dl:${b.dl}s;--r:${b.rot}deg">${b.t}</div></div>`).join('');

async function build() {
  const images = { icon: png(ICON) };
  for (const n of ['home', 'spend', 'patterns', 'balances', 'dues', 'privacy']) images[n] = png(path.join(SCREENS, n + '.png'));

  const scenes = SCENES.map((s, i) => sceneHtml(i === 0 ? { ...s, bubbles } : s, images)).join('\n');
  return `<!doctype html><html><head><meta charset="utf-8"><style>
*{box-sizing:border-box;margin:0;padding:0}
html,body{width:1080px;height:1920px;overflow:hidden;font-family:Inter,sans-serif;color:#fff;background:#5B3DF5}
body{background:linear-gradient(160deg,#6D4DFF 0%,#5B3DF5 45%,#1CC8EE 100%)}
.rib{position:absolute;border-radius:50%;filter:blur(90px);background:linear-gradient(90deg,rgba(255,255,255,0),rgba(255,255,255,.34),rgba(255,255,255,.12),rgba(255,255,255,0));
  animation:drift 12s ease-in-out infinite alternate}
.rib.a{width:1400px;height:420px;left:-300px;top:200px;transform:rotate(-8deg)}
.rib.b{width:1200px;height:360px;left:200px;top:1300px;transform:rotate(-12deg);animation-duration:15s;animation-delay:-4s}
@keyframes drift{from{translate:-80px 0}to{translate:120px 0}}
.glow{position:absolute;inset:0;background:radial-gradient(620px 440px at 16% 10%,rgba(255,255,255,.28),rgba(255,255,255,0) 70%),radial-gradient(560px 420px at 90% 88%,rgba(255,255,255,.22),rgba(255,255,255,0) 70%)}
.sc{position:absolute;inset:0;opacity:0;animation:scene var(--d) linear var(--s) forwards}
@keyframes scene{0%{opacity:0}4%{opacity:1}92%{opacity:1}100%{opacity:0}}
.head{position:absolute;top:190px;left:40px;right:40px;text-align:center;font-size:84px;font-weight:800;line-height:1.06;letter-spacing:-2.6px;
  animation:up .8s cubic-bezier(.2,.8,.2,1) calc(var(--s) + .2s) both}
.head .acc{background:linear-gradient(90deg,#FFFFFF,#CFF8FF);-webkit-background-clip:text;background-clip:text;color:transparent}
@keyframes up{from{transform:translateY(50px);opacity:0}to{transform:none;opacity:1}}
.phone{position:absolute;left:250px;top:560px;width:580px;height:1218px;padding:16px;border-radius:84px;background:#0E0C0B;
  box-shadow:0 0 0 3px #2A2760,0 50px 110px rgba(0,0,0,.35);animation:rise 1s cubic-bezier(.2,.8,.2,1) calc(var(--s) + .4s) both}
.scr{width:548px;height:1186px;border-radius:68px;overflow:hidden;background:#F4F2FF}
.scr img{display:block}
@keyframes rise{from{transform:translateY(180px);opacity:0}to{transform:none;opacity:1}}
.chip{position:absolute;left:0;right:0;margin:0 auto;width:max-content;padding:26px 44px;border-radius:999px;background:#fff;color:#1B1740;
  font-size:38px;font-weight:700;letter-spacing:-.4px;box-shadow:0 18px 40px rgba(0,0,0,.2);animation:pop .6s cubic-bezier(.2,1.4,.4,1) var(--p) both}
.chip.low{top:1360px}
@keyframes pop{from{transform:scale(.5);opacity:0}to{transform:none;opacity:1}}
.toast{position:absolute;left:90px;right:90px;top:1420px;padding:30px 36px;border-radius:32px;background:#fff;color:#1B1740;font-size:38px;font-weight:700;
  box-shadow:0 18px 40px rgba(0,0,0,.2);animation:slide .7s cubic-bezier(.2,.8,.2,1) var(--p) both}
@keyframes slide{from{transform:translateY(-120px);opacity:0}to{transform:none;opacity:1}}
.checks{position:absolute;left:0;right:0;top:1450px;display:flex;justify-content:center;gap:18px;flex-wrap:wrap;padding:0 40px}
.checks div{padding:16px 28px;border-radius:999px;background:#fff;color:#1B1740;font-size:34px;font-weight:700;animation:pop .5s cubic-bezier(.2,1.4,.4,1) var(--p) both}
.checks b{color:#1BA672;font-weight:800}
.sms-w{position:absolute;width:820px;animation:gather .9s cubic-bezier(.5,0,.2,1) var(--g) forwards}
.sms{width:100%;padding:30px 34px;border-radius:36px;background:#fff;color:#1B1740;font-size:36px;font-weight:600;line-height:1.3;box-shadow:0 18px 40px rgba(0,0,0,.18);
  transform:rotate(var(--r));animation:fly 1s cubic-bezier(.2,.8,.2,1) var(--dl) both}
@keyframes fly{from{transform:translateY(160px) rotate(var(--r));opacity:0}to{transform:translateY(0) rotate(var(--r));opacity:1}}
@keyframes gather{to{transform:translate(260px,-380px) scale(.12);opacity:0}}
.end .mark{position:absolute;left:340px;top:640px;width:400px;height:400px;border-radius:92px;box-shadow:0 30px 80px rgba(0,0,0,.2);animation:up .9s cubic-bezier(.2,.8,.2,1) calc(var(--s) + .2s) both}
.end .word{position:absolute;left:0;right:0;top:1100px;text-align:center;font-size:150px;font-weight:800;letter-spacing:-5px;animation:up .9s calc(var(--s) + .5s) both}
.end .sub{position:absolute;left:0;right:0;top:1290px;text-align:center;font-size:44px;font-weight:600;color:#E6FBFF;animation:up .9s calc(var(--s) + .8s) both}
.end .tag{position:absolute;left:0;right:0;top:1410px;text-align:center;font-size:64px;font-weight:800;letter-spacing:-1.8px;line-height:1.1;animation:up .9s calc(var(--s) + 1.1s) both}
.end .tag span{color:#E6FBFF}
.end .pills{position:absolute;left:0;right:0;top:1640px;display:flex;justify-content:center;gap:18px;animation:up .9s calc(var(--s) + 1.4s) both}
.end .pills div{padding:14px 30px;border-radius:999px;border:2px solid rgba(255,255,255,.85);font-size:30px;font-weight:600}
</style></head><body>
<div class="glow"></div>
<div class="rib a"></div><div class="rib b"></div>
${scenes}
</body></html>`;
}

async function main() {
  fs.mkdirSync(VIDEO_DIR, { recursive: true });
  const work = fs.mkdtempSync(path.join(os.tmpdir(), 'zelu-story-'));
  const htmlPath = path.join(work, 'story.html');
  fs.writeFileSync(htmlPath, await build());

  const browser = await chromium.launch();
  const ctx = await browser.newContext({ viewport: { width: 1080, height: 1920 }, deviceScaleFactor: 1,
    recordVideo: { dir: work, size: { width: 1080, height: 1920 } } });
  const page = await ctx.newPage();
  await page.goto('file://' + htmlPath);
  await page.waitForTimeout(DURATION_S * 1000);
  const webm = await page.video().path();
  await ctx.close();
  await browser.close();

  execFileSync('ffmpeg', ['-y', '-loglevel', 'error', '-i', webm, '-t', String(DURATION_S), '-r', '30',
    '-c:v', 'libx264', '-crf', '20', '-preset', 'medium', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', OUT]);
  fs.rmSync(work, { recursive: true, force: true });
  console.log('wrote', OUT);
}

main().catch((e) => { console.error(e); process.exit(1); });
