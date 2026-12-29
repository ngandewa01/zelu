// Opens the design mock in Chrome: every screen, version, light/dark, three widths; measures and presses everything.
import { chromium } from 'playwright-core';
import fs from 'fs';
const OUT = 'out'; fs.mkdirSync(OUT + '/pic', { recursive: true });
const URL_ = 'file://' + process.cwd() + '/../design/revamp-mock.html';
const b = await chromium.launch({ channel: 'chrome' });
const res = { shots: [], audits: [], clicks: [], errors: [], flows: {}, motion: [] };
const save = () => fs.writeFileSync(OUT + '/mock.json', JSON.stringify(res));

const audit = () => {
  const ph = document.getElementById('ph'), pr = ph.getBoundingClientRect(), o = { small: [], clip: [], over: [], noname: [], low: [], img: [], txt: '', dead: [] };
  const vis = e => { const r = e.getBoundingClientRect(), s = getComputedStyle(e); return r.width > 0 && r.height > 0 && s.visibility != 'hidden' && s.display != 'none' && +s.opacity > .05 };
  const R = e => { const r = e.getBoundingClientRect(); return [r.left, r.top, r.width, r.height].map(x => Math.round(x * 10) / 10) };
  const lab = e => (e.getAttribute('aria-label') || e.textContent || e.title || '').trim().replace(/\s+/g, ' ').slice(0, 60);
  const lum = c => { const f = c.map(v => { v /= 255; return v <= .03928 ? v / 12.92 : ((v + .055) / 1.055) ** 2.4 }); return .2126 * f[0] + .7152 * f[1] + .0722 * f[2] };
  const rgb = s => { let m = s.match(/rgba?\(([^)]+)\)/); if (m) { const a = m[1].split(/[ ,/]+/).map(Number); return [a[0], a[1], a[2], a[3] ?? 1] } m = s.match(/color\(srgb ([^)]+)\)/); if (m) { const a = m[1].split(/[ /]+/).map(Number); return [a[0] * 255, a[1] * 255, a[2] * 255, a[3] ?? 1] } return null };
  const bg = e => { let st = [], n = e; while (n) { const s = getComputedStyle(n); if (s.backgroundImage != 'none') return null; const c = rgb(s.backgroundColor); if (c && c[3] > 0) { st.push(c); if (c[3] >= 1) break } n = n.parentElement } let out = [255, 255, 255]; for (const c of st.reverse()) out = out.map((v, i) => v * (1 - c[3]) + c[i] * c[3]); return out };
  ph.querySelectorAll('a,button,input,[role=switch],[role=button]').forEach(e => { if (!vis(e)) return; const r = R(e);
    if (r[2] < 44 || r[3] < 44) o.small.push([lab(e), ...r, e.tagName]);
    if (!lab(e) && e.tagName != 'INPUT') o.noname.push([e.outerHTML.slice(0, 90), ...r]);
    if (e.tagName == 'A') { const h = e.getAttribute('href') || ''; const id = h.slice(1); if (!h || (h[0] == '#' && typeof S != 'undefined' && !S[id])) o.dead.push([lab(e), h, ...r]) } });
  ph.querySelectorAll('.chip,.seg span,.kv .pill,.field').forEach(e => { if (vis(e) && !e.closest('a,button') && e.tagName != 'BUTTON') o.dead.push([lab(e), 'plain ' + e.tagName.toLowerCase() + '.' + e.className, ...R(e)]) });
  const w = document.createTreeWalker(ph, NodeFilter.SHOW_TEXT); let n; const T = [];
  while (n = w.nextNode()) { const t = n.nodeValue.trim(); if (!t) continue; const e = n.parentElement; if (!e || !vis(e) || /STYLE|SCRIPT/.test(e.tagName)) continue; T.push(t);
    const s = getComputedStyle(e), rg = document.createRange(); rg.selectNodeContents(n); const q = rg.getBoundingClientRect(); if (!q.width) continue; const r = [q.left, q.top, q.width, q.height].map(x => Math.round(x * 10) / 10);
    const inScroll = (() => { let p = e; while (p && p != ph) { const c = getComputedStyle(p); if (/auto|scroll|hidden|clip/.test(c.overflowX) && p.scrollWidth > p.clientWidth + 1) return true; p = p.parentElement } return false })();
    if (!inScroll && (q.right > pr.right + 1 || q.left < pr.left - 1)) o.over.push([t.slice(0, 60), ...r]);
    let p = e; for (let i = 0; i < 3 && p; i++, p = p.parentElement) { const c = getComputedStyle(p); if (/hidden|clip/.test(c.overflowX) && p.scrollWidth > p.clientWidth + 1 && q.right > p.getBoundingClientRect().right + 1) { o.clip.push([t.slice(0, 60), ...r, c.textOverflow]); break } }
    const c = rgb(e.closest('svg') ? s.fill : s.color), B = bg(e); if (c && B && +s.opacity > .9) { const f = c.slice(0, 3).map((v, i) => v * c[3] + B[i] * (1 - c[3])); const a = lum(f), d = lum(B), k = (Math.max(a, d) + .05) / (Math.min(a, d) + .05), fs = parseFloat(s.fontSize), big = fs >= 24 || (fs >= 18.66 && +s.fontWeight >= 700); if (k < (big ? 3 : 4.5)) o.low.push([t.slice(0, 50), Math.round(k * 100) / 100, fs, ...r]) }
    if (parseFloat(s.fontSize) < 11) (o.tiny = o.tiny || []).push([t.slice(0, 40), parseFloat(s.fontSize), ...r]) }
  ph.querySelectorAll('img').forEach(e => { if (vis(e) && (!e.complete || !e.naturalWidth)) o.img.push(R(e)) });
  // text boxes that sit on top of each other
  const bx = []; const w2 = document.createTreeWalker(ph, NodeFilter.SHOW_TEXT); while (n = w2.nextNode()) { const t = n.nodeValue.trim(); if (!t || t.length < 2) continue; const e = n.parentElement; if (!vis(e) || e.closest('.toast,nav,.cd,.bs,option')) continue; const rg = document.createRange(); rg.selectNodeContents(n); const q = rg.getBoundingClientRect(); if (q.width) bx.push([t, q, e]) }
  o.lap = []; for (let i = 0; i < bx.length; i++) for (let j = i + 1; j < bx.length && j < i + 40; j++) { const a = bx[i][1], c = bx[j][1]; const x = Math.min(a.right, c.right) - Math.max(a.left, c.left), y = Math.min(a.bottom, c.bottom) - Math.max(a.top, c.top); if (x > 4 && y > 5 && !bx[i][2].contains(bx[j][2]) && !bx[j][2].contains(bx[i][2])) o.lap.push([bx[i][0].slice(0, 30), bx[j][0].slice(0, 30), Math.round(a.left), Math.round(a.top), Math.round(x), Math.round(y)]) }
  o.txt = T.join(' | ').slice(0, 9000); const sc = ph.querySelector('.scr'); o.sw = sc ? [sc.scrollWidth, sc.clientWidth, sc.scrollHeight, sc.clientHeight] : null; o.ph = R(ph); return o };

async function newPage(w, h, reduced) { const c = await b.newContext({ viewport: { width: w, height: h }, deviceScaleFactor: 2, hasTouch: true, isMobile: true, reducedMotion: reduced ? 'reduce' : 'no-preference' }); const p = await c.newPage();
  p.on('pageerror', e => res.errors.push([p._tag || '', String(e).slice(0, 300)])); p.on('console', m => { if (m.type() == 'error') res.errors.push([p._tag || '', m.text().slice(0, 300)]) }); await p.goto(URL_ + '#home'); await p.waitForTimeout(400); return p }
async function go(p, id, v, dark) { p._tag = id + '/' + (v || ''); await p.goto('about:blank'); await p.goto(URL_ + '#' + id); await p.waitForTimeout(250);
  if (v) await p.evaluate(v => { const s = document.getElementById('st'); s.value = v; s.onchange({ target: s }) }, v);
  if (dark) await p.evaluate(() => document.getElementById('mode').click()); await p.waitForTimeout(450) }

const p0 = await newPage(412, 915); const list = await p0.evaluate(() => G.flatMap(id => (VER[id] || [[null]]).map(v => [id, v[0]]))); res.list = list;
await p0.close();
const pool = async (jobs, n, mk, f) => { let i = 0; await Promise.all([...Array(n)].map(async () => { const p = await mk(); while (i < jobs.length) { const j = jobs[i++]; try { await f(p, j) } catch (e) { res.errors.push(['harness ' + JSON.stringify(j).slice(0, 80), String(e).slice(0, 200)]) } } await p.close() })) };

for (const [w, h, modes, pic] of [[412, 915, [0, 1], 1], [320, 640, [0], 1], [360, 760, [0], 0]])
  await pool(list.flatMap(x => modes.map(m => [...x, m])), 3, () => newPage(w, h), async (p, [id, v, m]) => { await go(p, id, v, m); const key = [id, v || 'x', m ? 'dark' : 'light', w].join('_');
    const a = await p.evaluate(audit); res.audits.push({ key, id, v, m, w, ...a });
    if (pic) { await p.screenshot({ path: `${OUT}/pic/${key}.jpg`, type: 'jpeg', quality: 62 });
      // scrolled parts
      if (!m || w == 412) { const n = await p.evaluate(() => { const s = document.querySelector('#ph .scr'); return s ? Math.min(4, Math.ceil(s.scrollHeight / s.clientHeight)) : 1 }); for (let k = 1; k < n; k++) { await p.evaluate(k => { const s = document.querySelector('#ph .scr'); s.scrollTop = k * s.clientHeight * .85 }, k); await p.waitForTimeout(150); await p.screenshot({ path: `${OUT}/pic/${key}_s${k}.jpg`, type: 'jpeg', quality: 60 }) } } } });
save();

// press every control
const seen = new Set();
const sig = () => [...document.querySelectorAll('#ph a,#ph button,#ph input,#ph [role=switch],#ph .chip,#ph .seg span,#ph .kv,#ph .field')].map((e, i) => { const r = e.getBoundingClientRect(); return [i, e.tagName + '|' + (e.className?.baseVal ?? e.className) + '|' + (e.getAttribute('aria-label') || e.textContent || '').trim().replace(/\s+/g, ' ').slice(0, 50) + '|' + (e.getAttribute('href') || ''), r.width > 0 && r.height > 0, !!e.disabled] });
const jobs = []; { const p = await newPage(412, 915); for (const [id, v] of list) { await go(p, id, v, 0); for (const [i, s, vis, dis] of await p.evaluate(sig)) { if (!vis || dis) continue; if (/^A\|tb |^A\|mid/.test(s) && id != 'home') continue; const k = id + s; if (seen.has(k)) continue; if (/BUTTON\|(d |dd|k)/.test(s) && Math.abs(s.length) && [...seen].filter(x => x.startsWith(id + s.slice(0, 9))).length > 6) continue; seen.add(k); jobs.push([id, v, i, s]) } } await p.close() }
await pool(jobs, 4, () => newPage(412, 915), async (p, [id, v, i, s]) => { await go(p, id, v, 0);
  const before = await p.evaluate(() => [location.hash, document.getElementById('ph').innerHTML.replace(/style="[^"]*"/g, ''), document.getElementById('toast')?.hidden]);
  const r = await p.evaluate(i => { const e = [...document.querySelectorAll('#ph a,#ph button,#ph input,#ph [role=switch],#ph .chip,#ph .seg span,#ph .kv,#ph .field')][i]; if (!e) return null; e.scrollIntoView({ block: 'center' }); const q = e.getBoundingClientRect(); const x = q.left + q.width / 2, y = q.top + q.height / 2, t = document.elementFromPoint(x, y); return { x, y, r: [q.left, q.top, q.width, q.height].map(Math.round), hit: !!t && (e.contains(t) || t.contains(e)), top: t ? (t.className?.baseVal ?? t.className) + '' : '' } }, i);
  if (!r) return; const n0 = res.errors.length; await p.mouse.click(r.x, r.y); await p.waitForTimeout(650);
  const after = await p.evaluate(() => [location.hash, document.getElementById('ph').innerHTML.replace(/style="[^"]*"/g, ''), document.getElementById('toast')?.hidden, document.getElementById('toast')?.innerText, document.activeElement?.tagName, document.querySelector('#ph .scr')?.innerText.slice(0, 300)]);
  const c = { id, v, i, s, ...r, from: before[0], to: after[0], dom: before[1] != after[1], toast: after[2] === false ? after[3] : null, focus: after[4], err: res.errors.length > n0 };
  if (after[0] == before[0] && c.dom) { c.pic = `click_${id}_${v || 'x'}_${i}`; await p.screenshot({ path: `${OUT}/pic/${c.pic}.jpg`, type: 'jpeg', quality: 55 }) }
  res.clicks.push(c) });
save();

// flows
const F = res.flows; const p = await newPage(412, 915); const txt = () => p.evaluate(() => document.getElementById('ph').innerText); const tap = async s => { await p.locator(s).first().click({ timeout: 1500 }); await p.waitForTimeout(250) }; const shot = n => p.screenshot({ path: `${OUT}/pic/flow_${n}.jpg`, type: 'jpeg', quality: 62 });
const flow = async (n, f) => { try { F[n] = await f() } catch (e) { F[n] = 'ERR ' + String(e).slice(0, 200) } };
const keys = async s => { for (const k of s) await tap(`#ad .k[data-k="${k == '<' ? 'b' : k}"]`) };
for (const [n, e] of Object.entries({ div0: '5÷0', dec: '1.005', long: '99999999', long2: '99999999×99999999', neg: '5−9', zero: '000', dot: '.', opfirst: '+5', trail: '12+', chain: '100+50×2', back: '12<<<' })) await flow('add_' + n, async () => { await go(p, 'add', 'ex'); await keys(e); await shot('add_' + n); return p.evaluate(() => document.querySelector('#ad .amt').innerText + ' || ' + document.querySelector('#ad .save').innerText + ' || dis=' + document.querySelector('#ad .save').disabled + ' w=' + document.querySelector('#ad .num').scrollWidth + '/' + document.querySelector('#ad .amt').clientWidth) });
await flow('add_saved', async () => { await go(p, 'add', 'ex'); await keys('777'); await tap('#ad .cat'); await tap('#ad .save'); await p.waitForTimeout(700); const h = await txt(); await p.evaluate(() => location.hash = 'payments'); await p.waitForTimeout(500); return { home: h.slice(0, 700), home777: h.includes('777'), pay777: (await txt()).includes('777'), hash: await p.evaluate(() => location.hash) } });
await flow('add_transfer_same', async () => { await go(p, 'add', 'tr'); await keys('50'); await tap('#ad [data-pop=to]'); await shot('add_to'); await tap('#ad [data-acc="Cash"]'); return p.evaluate(() => document.querySelector('#ad .save').innerText + ' dis=' + document.querySelector('#ad .save').disabled) });
await flow('add_note_kept', async () => { await go(p, 'add', 'ex'); await p.fill('#adn', 'lunch with team'); await keys('5'); return p.evaluate(() => document.getElementById('adn').value) });
await flow('add_search_none', async () => { await go(p, 'add', 'pick'); await p.fill('#adq', 'zzz'); await p.waitForTimeout(200); await shot('add_search_none'); return (await txt()).slice(0, 400) });
for (const t of ['chai 30', 'chai 30 rupees and samosa 40', 'auto 60.50', 'rent 18,000', '30 chai', 'dinner', 'paid 500 to Ravi', 'coffee 1.5k', 'petrol 5 lakh', 'chai -30', '₹99 lunch', 'got 2000 from mom', 'doodh 60', '<b>x</b> 10', 'kal salary 52000']) await flow('voice_' + t, async () => { await go(p, 'voice', 'idle'); await p.fill('#vin', t); await p.press('#vin', 'Enter'); await p.waitForTimeout(400); const r = (await txt()).replace(/\n+/g, ' | ').slice(0, 260); if (/ravi|1\.5k|60\.50|mom/.test(t)) await shot('voice_' + t.replace(/\W/g, '_')); return r });
await flow('bill_pay_all', async () => { await go(p, 'bills', 'now'); const a = (await txt()).slice(0, 200); for (let k = 0; k < 6; k++) { const n = await p.locator('#ph [data-act^="pay:"]').count(); if (!n) break; await tap('#ph [data-act^="pay:"]') } await shot('bills_all_paid'); const z = await txt(); await p.evaluate(() => location.hash = 'home'); await p.waitForTimeout(500); return { a, z: z.slice(0, 500), home: (await txt()).slice(0, 1500) } });
await flow('delete_payment', async () => { await go(p, 'payment', null); await tap('text=Delete payment'); return { hash: await p.evaluate(() => location.hash), t: (await txt()).slice(0, 500), still: /BigBasket/.test(await txt()) } });
await flow('search', async () => { await go(p, 'search', null); return { inputs: await p.locator('#ph input').count(), t: (await txt()).slice(0, 300) } });
await flow('category_any', async () => { await go(p, 'insights', null); const r = []; const n = await p.locator('#cv .ball').count(); for (let i = 0; i < n; i++) { await go(p, 'insights', null); const l = p.locator('#cv .ball').nth(i); await l.scrollIntoViewIfNeeded(); const t = await l.innerText(); await l.click(); await p.waitForTimeout(350); r.push([t.replace(/\n/g, ' '), (await txt()).slice(0, 60).replace(/\n/g, ' ')]) } return r });
await flow('payment_any', async () => { const r = []; for (let i = 0; i < 6; i++) { await go(p, 'payments', 'list'); const l = p.locator('#py .ptr, #py [data-pid], #py .prow, #py button').nth(6 + i); const t = await l.innerText().catch(() => ''); await l.click({ timeout: 1000 }).catch(() => 0); await p.waitForTimeout(350); r.push([t.replace(/\n/g, ' ').slice(0, 60), await p.evaluate(() => location.hash), (await txt()).slice(0, 80).replace(/\n/g, ' ')]) } return r });
// months: every tab for every month and range, all amounts
await flow('months', async () => { const o = {}; await go(p, 'home', 'pace'); for (const m of [11, 10, 9, 5, 0]) for (const t of ['home', 'payments', 'insights', 'bills']) { await p.evaluate(([m, t]) => { APR = 'month'; APPM = m; location.hash = t }, [m, t]); await p.waitForTimeout(150); await p.evaluate(() => apGo()); await p.waitForTimeout(1100); o[m + '_' + t] = (await txt()).replace(/\n+/g, ' | ').slice(0, 1600); if (m == 9 || m == 0) await shot('month' + m + '_' + t) } for (const r of ['m3', 'm6', 'year']) for (const t of ['home', 'payments', 'insights', 'bills']) { await p.evaluate(([r, t]) => { APR = r; APPM = 11; APE = 11; location.hash = t }, [r, t]); await p.waitForTimeout(150); await p.evaluate(() => apGo()); await p.waitForTimeout(700); o[r + '_' + t] = (await txt()).replace(/\n+/g, ' | ').slice(0, 1600); await shot('range_' + r + '_' + t) } return o });
await flow('back', async () => { await go(p, 'home', 'pace'); const h = []; for (const x of ['payments', 'payment', 'catpick']) { await p.evaluate(x => location.hash = x, x); await p.waitForTimeout(250) } for (let i = 0; i < 4; i++) { await p.goBack().catch(() => 0); await p.waitForTimeout(250); h.push(await p.evaluate(() => location.hash)) } await go(p, 'insights', null); await p.locator('#cv #grid .d[data-d="13"]').click(); await p.waitForTimeout(500); await shot('day13'); await p.goBack().catch(() => 0); await p.waitForTimeout(400); h.push('after back with day card open: ' + p.url().slice(-20)); return h });
await flow('days', async () => { const o = {}; for (const d of [2, 4, 5, 13, 18, 24, 29, 30, 31]) { await go(p, 'insights', null); await p.locator(`#cv #grid .d[data-d="${d}"]`).click(); await p.waitForTimeout(600); o[d] = await p.evaluate(() => document.getElementById('pop').innerText.replace(/\n+/g, ' | ')); await shot('day' + d) } return o });
await flow('sheet_mid_scroll', async () => { await go(p, 'insights', null); await p.locator('#cv .apt, #cv .apm button').nth(1).click(); await p.waitForTimeout(500); await shot('period_sheet'); await p.keyboard.press('Escape'); await p.waitForTimeout(400); return { escCloses: await p.locator('.apsh').count() } });
await flow('longpress', async () => { await go(p, 'home', 'pace'); const bb = await p.locator('#ph .tab .mid').boundingBox(); await p.mouse.move(bb.x + bb.width / 2, bb.y + bb.height / 2); await p.mouse.down(); await p.waitForTimeout(700); await p.mouse.up(); await p.waitForTimeout(400); return p.evaluate(() => location.hash) });
save();
// motion with "reduce motion" on
const pr = await newPage(412, 915, true); for (const [id, v] of list) { await go(pr, id, v, 0); res.motion.push([id, v, await pr.evaluate(() => document.getAnimations().map(a => [a.animationName || a.transitionProperty || '', a.effect?.getTiming().iterations === Infinity, a.playState, (a.effect?.target?.className?.baseVal ?? a.effect?.target?.className ?? '') + '']).filter(a => a[2] == 'running').slice(0, 12))]) }
// text 200%
await pool(list, 3, () => newPage(412, 915), async (p, [id, v]) => { await go(p, id, v, 0); await p.evaluate(() => document.documentElement.style.zoom = 1.3); await p.waitForTimeout(300); const a = await p.evaluate(audit); res.audits.push({ key: id + '_' + (v || 'x') + '_zoom', id, v, zoom: 1, over: a.over, clip: a.clip, lap: a.lap, sw: a.sw }) });
save(); await b.close(); console.log('shots', fs.readdirSync(OUT + '/pic').length, 'clicks', res.clicks.length, 'errors', res.errors.length);
