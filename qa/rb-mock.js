// Opens the approved Zelu mock (design/mock/final.html) in Chrome at phone size and saves, for each screen,
// theme, light/dark and data state: pictures (whole screen, then each scrolled page) and a JSON of every
// visible element's box and computed style. Made-up data only. Usage: node rb-mock.js <mock> <out> [w] [only]
const { chromium } = require('playwright-core'); const fs = require('fs'), path = require('path');
const [file, out, W = '360', only = ''] = process.argv.slice(2); const w = +W, H = 800;
const grab = () => {
  const ph = document.getElementById('app'), P = ph.getBoundingClientRect(), scr = document.querySelector('.screen.active'), y0 = scr ? scr.scrollTop : 0, r = [];
  const keep = ['fontSize','fontWeight','fontStretch','fontFamily','lineHeight','letterSpacing','color','backgroundColor','backgroundImage','borderRadius','borderTop','borderBottom','borderLeft','borderRight','outline','boxShadow','padding','margin','gap','opacity','textAlign','textTransform','fill','stroke','strokeWidth','strokeDasharray','filter','transform','position','display','justifyContent','alignItems','whiteSpace','textOverflow','overflow','zIndex'];
  const skip = ['none','normal','0px','rgba(0, 0, 0, 0)','1','start','static','visible','auto','0'];
  const els = [...(scr ? scr.querySelectorAll('*') : []), ...document.querySelectorAll('#bar, #bar *, .status, .status *, .ov.open, .ov.open *')];
  els.forEach(e => {
    const b = e.getBoundingClientRect(), c = getComputedStyle(e); if (!b.width || !b.height || c.visibility == 'hidden' || c.display == 'none') return;
    const inSvg = e.closest('svg') && e.tagName.toLowerCase() != 'svg';
    const s = {}; for (const k of keep) { const v = c[k]; if (v && !skip.includes(v)) s[k] = String(v).slice(0, 240) }
    const o = { tag: e.tagName.toLowerCase(), id: e.id || undefined, cls: (e.getAttribute('class') || '').slice(0, 80) || undefined, label: e.getAttribute('aria-label') || undefined,
      text: [...e.childNodes].filter(n => n.nodeType == 3).map(n => n.textContent.trim()).filter(Boolean).join(' ').slice(0, 160) || undefined,
      x: +(b.left - P.left).toFixed(2), y: +(b.top - P.top + (e.closest('.screen') ? y0 : 0)).toFixed(2), w: +b.width.toFixed(2), h: +b.height.toFixed(2), s };
    if (inSvg) { o.svg = 1; for (const a of ['d','x','y','width','height','rx','cx','cy','r','x1','y1','x2','y2','points']) if (e.getAttribute(a) != null) o[a] = e.getAttribute(a).slice(0, 2000) }
    if (e.tagName.toLowerCase() == 'svg') o.viewBox = e.getAttribute('viewBox') || undefined;
    r.push(o);
  });
  const vars = {}; const cs = getComputedStyle(document.documentElement); for (const k of ['--bg','--surf','--chip','--sheet','--key','--ink','--ink2','--ink3','--line','--fig','--acc','--onacc','--plus','--onplus','--bar','--pos','--warn','--font','--figW','--headW','--titleW','--wordW','--e1','--e2','--e3']) vars[k] = cs.getPropertyValue(k).trim();
  return { els: r, vars, scrollH: scr ? scr.scrollHeight : 0, clientH: scr ? scr.clientHeight : 0 };
};
const STATES = [];
for (const skin of ['flick', 'chit']) for (const dark of [0, 1]) {
  for (const mode of ['sms', 'new', 'hand']) STATES.push({ tab: 'home', skin, dark, mode });
  for (const n of [2, 1, 0]) STATES.push({ tab: 'home', skin, dark, mode: 'sms', rcap: n });
  for (const tab of ['payments', 'bills', 'insights']) STATES.push({ tab, skin, dark, mode: 'sms' });
  for (const act of ['menu', 'per', 'safe', 'add', 'addsum', 'past', 'three', 'all', 'toast']) STATES.push({ tab: 'home', skin, dark, mode: 'sms', act });
}
(async () => {
  fs.mkdirSync(out, { recursive: true }); const br = await chromium.launch({ channel: 'chrome' }); const log = [];
  for (const st of STATES) {
    const n = [st.tab + (st.act ? '-' + st.act : ''), st.mode + (st.rcap != null ? 'r' + st.rcap : ''), st.skin, st.dark ? 'dark' : 'light', w].join('_');
    if (only && !n.includes(only)) continue;
    const ctx = await br.newContext({ viewport: { width: w, height: H }, deviceScaleFactor: 3, reducedMotion: 'no-preference' });
    await ctx.addInitScript(s => { try { localStorage.setItem('zelu.skin', s.skin); localStorage.setItem('zelu.dark', s.dark ? '1' : '0') } catch (e) { } }, st);
    const pg = await ctx.newPage(); pg.on('pageerror', e => log.push('pageerror ' + n + ' ' + e.message));
    try {
      await pg.goto('file://' + path.resolve(file)); await pg.waitForLoadState('networkidle').catch(() => {}); await pg.evaluate(() => document.fonts.ready); await pg.waitForTimeout(2600);
      if (st.mode != 'sms') { await pg.evaluate(m => setMode(m), st.mode); await pg.waitForTimeout(2600) }
      if (st.rcap != null) { await pg.evaluate(v => { S.rcap = v; renderHome({}) }, st.rcap); await pg.waitForTimeout(1500) }
      if (st.tab != 'home') { await pg.evaluate(t => go(t), st.tab); await pg.waitForTimeout(3000) }
      if (st.act) {
        await pg.evaluate(a => {
          if (a == 'menu') openMenu(document.querySelector('[data-act=menu]')); else if (a == 'per') openPer(document.querySelector('#figK')); else if (a == 'safe') openSafe();
          else if (a == 'past') changeMonth(-1); else if (a == 'three') setPeriod('3'); else if (a == 'all') setPeriod('all'); else if (a == 'toast') toast('Added \u20b9900 chai, cash', function () { });
          else {   // the + sheet for a payment: the mock's own first openAdd and paintAdd, which a later part of the file replaces
            const on = (q, f) => document.querySelectorAll(q).forEach((b, i) => b.classList.toggle('on', f(b, i)));
            on('#seg button', (b, i) => i == 0); on('#viaChips .chip', b => b.dataset.act == 'via:Cash'); on('#catChips .chip', b => b.dataset.act == 'acat:Food');
            document.querySelector('#addBig').textContent = a == 'add' ? '\u20b90' : '\u20b9900'; document.querySelector('#expr').textContent = a == 'add' ? '' : '100 + 800 =';
            document.querySelector('.key.ok').innerHTML = 'Save'; showOv('ov-add', document.querySelector('#plusBtn'));
          }
        }, st.act);
        await pg.waitForTimeout(1500);
        const sheet = await pg.evaluate(() => { const o = [...document.querySelectorAll('.ov.open .sheet')].pop(); return o ? [o.scrollHeight, o.clientHeight] : null });
        fs.writeFileSync(path.join(out, n + '.json'), JSON.stringify(await pg.evaluate(grab)));
        await (await pg.$('#app')).screenshot({ path: path.join(out, n + '.png') });
        if (sheet && sheet[0] > sheet[1] + 4) {
          await pg.evaluate(() => { const o = [...document.querySelectorAll('.ov.open .sheet')].pop(); o.scrollTop = o.scrollHeight });
          await pg.waitForTimeout(700);
          fs.writeFileSync(path.join(out, n + '_s2.json'), JSON.stringify(await pg.evaluate(grab)));
          await (await pg.$('#app')).screenshot({ path: path.join(out, n + '_s2.png') });
        }
        log.push('ok ' + n + ' sheet ' + JSON.stringify(sheet)); await ctx.close(); continue;
      }
      fs.writeFileSync(path.join(out, n + '.json'), JSON.stringify(await pg.evaluate(grab)));
      await (await pg.$('#app')).screenshot({ path: path.join(out, n + '.png') });
      const sh = await pg.evaluate(() => { const s = document.querySelector('.screen.active'); return [s.scrollHeight, s.clientHeight] });
      const maxY = sh[0] - sh[1], step = sh[1] - 160;
      for (let y = step, i = 2; maxY > 4 && i < 9; y += step, i++) {
        const yy = Math.min(y, maxY);
        await pg.evaluate(v => { document.querySelector('.screen.active').scrollTop = v }, yy); await pg.waitForTimeout(900);
        fs.writeFileSync(path.join(out, n + '_p' + i + '.json'), JSON.stringify(await pg.evaluate(grab)));
        await (await pg.$('#app')).screenshot({ path: path.join(out, n + '_p' + i + '.png') });
        if (yy >= maxY) break;
      }
      log.push('ok ' + n + ' ' + sh.join('/'));
    } catch (e) { log.push('FAIL ' + n + ' ' + e.message.split('\n')[0]) }
    await ctx.close();
  }
  await br.close(); fs.writeFileSync(path.join(out, 'log.txt'), log.join('\n')); console.log(log.join('\n'));
})();
