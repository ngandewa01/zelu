// Boxes and type of the mock's Bills, for exact places. Made-up data only.
const { chromium } = require('playwright-core'); const path = require('path');
(async () => { const br = await chromium.launch({ channel: 'chrome' });
  for (const w of [360, 320]) for (const skin of ['flick', 'chit']) {
    const ctx = await br.newContext({ viewport: { width: w, height: 800 }, deviceScaleFactor: 2 }); await ctx.addInitScript(s => { localStorage.setItem('zelu.skin', s); localStorage.setItem('zelu.dark', '0') }, skin);
    const pg = await ctx.newPage(); await pg.goto('file://' + path.resolve('../design/mock/final.html')); await pg.evaluate(() => document.fonts.ready); await pg.waitForTimeout(1800);
    const grab = (sel, root) => pg.evaluate(([sel]) => sel.flatMap(q => [...document.querySelectorAll(q)].filter(e => e.getBoundingClientRect().height && e.closest('.screen.active, .ov.open, .status, header, body')).slice(0, 4).map(e => { const b = e.getBoundingClientRect(), c = getComputedStyle(e); const r = document.createRange(); r.selectNodeContents(e); const t = r.getBoundingClientRect(); return [q, (e.textContent || '').trim().slice(0, 24), [b.x, b.y, b.width, b.height].map(v => +v.toFixed(1)).join(' '), 'text ' + [t.x, t.y, t.width, t.height].map(v => +v.toFixed(1)).join(' '), c.fontSize, c.lineHeight, c.fontStretch, c.letterSpacing, c.borderWidth].join(' | ') })), [sel]);
    await pg.evaluate(() => go('bills')); await pg.waitForTimeout(2500);
    console.log('== ' + skin + ' ' + w); console.log((await grab(['#s-bills h1', '#bFig', '.bfig .fk', '.bfig .marr', '.bfig .rbtn', '.bsub', '.bpb', '#s-bills .sh h2', '#s-bills .sh', '.chit', '.chit [class*=st] ', '.chit [class*=st] *', '.badd', '.bpm', '.bpm *', '.bstamp'])).join('\n'));
    if (skin == 'flick') { await pg.evaluate(() => document.querySelector('[data-act="badd"]').click()); await pg.waitForTimeout(900); console.log((await grab(['.ov.open input'])).join('\n')) }
    await ctx.close() } await br.close() })();
