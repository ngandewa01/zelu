// Usage: node mock-measure.js <path to design/revamp-mock.html> <out folder> [phone widths, default 360,412]
// For every screen, state and theme of the design file: a 3x picture of the phone, the full scrolled content, and a
// JSON of every visible element's box, font, colour, radius, border, shadow and gap. Made-up data only.
const { chromium } = require('playwright-core'); const fs = require('fs'), path = require('path');
const [file, out, ws = '360,412'] = process.argv.slice(2);
const grab = () => {
  const ph = document.getElementById('ph'), P = ph.getBoundingClientRect(), scr = [...ph.querySelectorAll('.scr')].pop();
  const y0 = scr ? scr.scrollTop : 0, r = [];
  const keep = { fontSize: 1, fontWeight: 1, lineHeight: 1, letterSpacing: 1, color: 1, backgroundColor: 1, backgroundImage: 1, borderRadius: 1, borderTop: 1, boxShadow: 1, padding: 1, margin: 1, gap: 1, opacity: 1, fontFamily: 1, fontVariantNumeric: 1, textAlign: 1, fill: 1, stroke: 1 };
  ph.querySelectorAll('*').forEach(e => {
    const b = e.getBoundingClientRect(), c = getComputedStyle(e); if (!b.width || !b.height || c.visibility == 'hidden' || c.display == 'none') return;
    if (e.closest('svg') && e.tagName != 'svg') return;
    const s = {}; for (const k in keep) { const v = c[k]; if (v && !['none', 'normal', '0px', 'rgba(0, 0, 0, 0)', '1', 'start'].includes(v)) s[k] = String(v).slice(0, 200) }
    r.push({ tag: e.tagName.toLowerCase(), id: e.id || undefined, cls: (e.getAttribute('class') || '').slice(0, 60) || undefined, label: e.getAttribute('aria-label') || undefined,
      text: [...e.childNodes].filter(n => n.nodeType == 3).map(n => n.textContent.trim()).filter(Boolean).join(' ').slice(0, 120) || undefined,
      x: +(b.left - P.left).toFixed(1), y: +(b.top - P.top + y0).toFixed(1), w: +b.width.toFixed(1), h: +b.height.toFixed(1), s });
  });
  return r;
};
(async () => {
  fs.mkdirSync(out, { recursive: true }); const br = await chromium.launch({ channel: 'chrome' }); const log = [];
  for (const w of ws.split(',').map(Number)) for (const dark of [0, 1]) {
    const pg = await br.newPage({ viewport: { width: w, height: 860 }, deviceScaleFactor: 3 });
    pg.on('pageerror', e => log.push('pageerror ' + e.message));
    const list = [];
    await pg.goto('file://' + path.resolve(file) + '#home'); await pg.waitForTimeout(800);
    await pg.addStyleTag({ content: 'body{display:block!important;padding:0!important}header.top:not(#ph *),nav.idx{position:static}#ph{border-radius:0!important;height:780px!important;width:' + w + 'px!important;margin:0!important;box-shadow:none!important}' });
    const ids = await pg.$$eval('#sc option', o => o.map(x => x.value));
    for (const id of ids) {
      await pg.evaluate(h => { location.hash = h }, id); await pg.waitForTimeout(500);
      const sts = await pg.$$eval('#st option', o => o.map(x => x.value)).catch(() => []); const hid = await pg.$eval('#st', e => e.hidden);
      for (const st of hid ? [''] : sts) list.push([id, st]);
    }
    for (const [id, st] of list) {
      const n = [id, st || 'base', dark ? 'dark' : 'light', w].join('_');
      try {
        await pg.evaluate(h => { location.hash = h }, id); await pg.waitForTimeout(250);
        if (st) { await pg.$eval('#st', (e, v) => { e.value = v; e.dispatchEvent(new Event('change', { bubbles: true })) }, st) }
        const isDark = await pg.$eval('#ph', e => e.classList.contains('dark')); if (isDark != !!dark) await pg.$eval('#mode', e => e.click());
        await pg.waitForTimeout(2600);
        fs.writeFileSync(path.join(out, n + '.json'), JSON.stringify(await pg.evaluate(grab)));
        await (await pg.$('#ph')).screenshot({ path: path.join(out, n + '.jpg'), type: 'jpeg', quality: 88 });
        const H = await pg.evaluate(() => { const s = [...document.querySelectorAll('#ph .scr')].pop(); return s ? s.scrollHeight : 780 });
        if (H > 800) for (let y = 620, i = 2; y < H - 160; y += 620, i++) {
          await pg.evaluate(v => { const s = [...document.querySelectorAll('#ph .scr')].pop(); s.scrollTop = v }, y); await pg.waitForTimeout(500);
          await (await pg.$('#ph')).screenshot({ path: path.join(out, n + '_p' + i + '.jpg'), type: 'jpeg', quality: 88 });
        }
        await pg.evaluate(() => { const s = [...document.querySelectorAll('#ph .scr')].pop(); if (s) s.scrollTop = 0 });
        log.push('ok ' + n + ' height ' + H);
      } catch (e) { log.push('FAIL ' + n + ' ' + e.message.split('\n')[0]) }
    }
    await pg.close();
  }
  await br.close(); fs.writeFileSync(path.join(out, 'log.txt'), log.join('\n')); console.log(log.join('\n'));
})();
