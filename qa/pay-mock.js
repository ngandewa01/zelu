// Pictures of the mock's Payments, payment page and shop page, named as QaPaymentsTest names the app's. node pay-mock.js <mock> <out> <width>
const { chromium } = require('playwright-core'); const fs = require('fs'), path = require('path');
const [file, out, W = '360', only = ''] = process.argv.slice(2); const w = +W, H = w == 320 ? 711 : 800;
const src = fs.readFileSync(path.join(__dirname, 'rb-mock.js'), 'utf8'); const grab = eval('(' + src.slice(src.indexOf('const grab = ') + 13, src.indexOf('const STATES')).trim().replace(/;$/, '') + ')');
const page = (n, id) => ({ n: 'page_' + n, js: `openPage('${id}')`, sheet: '#pgSheet' });
const click = s => `document.querySelector('${s}').click()`;
const LIST = [
  { n: 'main_sms', scroll: 4 }, { n: 'search', js: 'openSearch()' }, { n: 'search_none', js: `openSearch();S.pay.q='zzz';refreshPayments({top:true})` }, { n: 'search_swiggy', js: `openSearch();S.pay.q='swiggy';refreshPayments({top:true})` }, { n: 'chip', js: click('[data-act="pchip:Food"]'), scroll: 2 }, { n: 'filter', js: `openFilter(document.querySelector('[data-act=pfilter]'))` },
  { n: 'naming', js: `openSort(document.querySelector('[data-act=sort]'))` }, page('dmart', 't1'), page('twin', 'fsw2'), page('unnamed', 'fu1'), page('amazon', 'famz'), page('refund', 'fref'), page('loan', 'femi'), page('meera', 't9'), page('cash', 't7'), page('move', 'ftr2'),
  { n: 'shop', js: `openPage('t2')`, then: `openShop()`, sheet: '#shopSheet' }, { n: 'nov', js: 'S.month=0;refreshPayments({top:true})', scroll: 2 }, { n: 'three', js: `setPeriod('3')` },
  { n: 'hidden', js: click('[data-act=mask]') }, { n: 'main_new', mode: 'new' }, { n: 'main_hand', mode: 'hand' },
  { n: 'category', js: `openPage('t1')`, then: `openCatSheet()` }, { n: 'rename', js: `openPage('t1')`, then: `openRename()` }, { n: 'split', js: `openPage('t1')`, then: `openSplit()` },
  { n: 'split_two', js: `openPage('t1')`, then: `openSplit()`, then2: click('[data-act^="spadd:"]') }, { n: 'split_amount', js: `openPage('t1')`, then: `openSplit();` + click('[data-act^="spadd:"]'), then2: `document.querySelectorAll('[data-act^="spmode:"]')[1].click()` },
  { n: 'page_split', js: `openPage('t1')`, then: `openSplit();` + click('[data-act^="spadd:"]'), then2: click('[data-act=spsave]'), sheet: '#pgSheet' },
  { n: 'page_out', js: `openPage('t1')`, then: click('[data-act=pgout]') }, { n: 'page_note', js: `openPage('t1')`, then: click('[data-act=pgnote]') },
  { n: 'refundlist', js: `openPage('famz')`, then: click('[data-act="pgpick:rf"]') + `;document.querySelector('[data-act="pgpick:rf"]').scrollIntoView()` }, { n: 'duplicate', js: `openPage('fsw2')`, then: click('[data-act^="pgdup:"]'), sheet: '#pgSheet' },
  { n: 'delete', js: `openPage('t5')`, then: click('[data-act=pgdel]') }, { n: 'shopmonth', js: `openPage('t2')`, then: 'openShop()', then2: `[...document.querySelectorAll('#ov-shop [data-act^="shmon:"]')].slice(-3)[0].dispatchEvent(new MouseEvent('click',{bubbles:true}))`, sheet: '#shopSheet' },
  { n: 'period', js: click('[data-act=period]') }, { n: 'showthem', js: click('[data-act=punk]') }, { n: 'half', js: `document.querySelector('.screen.active').scrollTop=230` }, { n: 'filtered', js: `S.pay.accs=['cc'];S.pay.order='big';refreshPayments({top:true})` },
  { n: 'day', js: 'stripJump(18)', then: '1' }, { n: 'rows_move', js: 'stripJump(1)', then: '1' }, { n: 'rows_loan', js: 'stripJump(14)', then: '1' },
  { n: 'refunded', js: `openPage('famz')`, then: click('[data-act="pgpick:rf"]'), then2: click('[data-act^="pgrf:"]'), sheet: '#pgSheet' },
  { n: 'rows_refunded', js: `openPage('famz')`, then: click('[data-act="pgpick:rf"]') + ';' + click('[data-act^="pgrf:"]'), then2: `closeOv();setTimeout(()=>stripJump(12),300)`, wait: 1500 },
  { n: 'rows_duplicate', js: `openPage('fsw2')`, then: click('[data-act^="pgdup:"]'), then2: `closeOv();setTimeout(()=>stripJump(22),300)`, wait: 1500 },
  { n: 'tags', js: `openPage('t1')`, then: `openSplit();` + click('[data-act^="spadd:"]') + ';' + click('[data-act=spsave]'), then2: `closeOv();setTimeout(()=>stripJump(23),300)`, wait: 1500 },
  { n: 'deleted', js: `openPage('t5')`, then: click('[data-act=pgdel]'), then2: click('[data-act="cf:go"]'), wait: 1200 },
  { n: 'naming_done', js: `openSort(document.querySelector('[data-act=sort]'))`, loop: 1 }];
(async () => {
  fs.mkdirSync(out, { recursive: true }); const br = await chromium.launch({ channel: 'chrome' }); const log = [];
  for (const skin of ['flick', 'chit']) for (const dark of [0, 1]) for (const st of LIST) {
    if (only && only != skin + dark) continue;
    const n = st.n + '_' + skin + '_' + (dark ? 'dark' : 'light') + '_' + w;
    const ctx = await br.newContext({ viewport: { width: w, height: H }, deviceScaleFactor: 2, reducedMotion: 'reduce' });
    await ctx.addInitScript(s => { try { localStorage.setItem('zelu.skin', s.skin); localStorage.setItem('zelu.dark', s.dark ? '1' : '0') } catch (e) { } }, { skin, dark });
    const pg = await ctx.newPage(); pg.on('pageerror', e => log.push('pageerror ' + n + ' ' + e.message));
    try {
      await pg.goto('file://' + path.resolve(file)); await pg.evaluate(() => document.fonts.ready); await pg.waitForTimeout(500);
      if (st.mode) { await pg.evaluate(m => setMode(m), st.mode); await pg.waitForTimeout(400) }
      await pg.evaluate(() => go('payments')); await pg.waitForTimeout(700);
      for (const js of [st.js, st.then, st.then2]) if (js) { await pg.evaluate(j => { (0, eval)(j) }, js); await pg.waitForTimeout(900) }
      if (st.wait) await pg.waitForTimeout(st.wait);
      if (st.loop) for (let i = 0; i < 6; i++) { await pg.evaluate(() => document.querySelector('[data-act^="scat:"]')?.click()); await pg.waitForTimeout(1100) }
      const save = async m => { fs.writeFileSync(path.join(out, m + '.json'), JSON.stringify(await pg.evaluate(grab))); await (await pg.$('#app')).screenshot({ path: path.join(out, m + '.jpg'), type: 'jpeg', quality: 80 }) };
      await save(n);
      const sel = st.sheet || (st.scroll ? '.screen.active' : null), max = st.sheet ? 3 : st.scroll || 1;
      for (let i = 1; sel && i < max; i++) { const more = await pg.evaluate(([s, d]) => { const e = document.querySelector(s), y = e.scrollTop; e.scrollTop = y + e.clientHeight * d; return e.scrollTop > y + 2 }, [sel, 0.72]); if (!more) break; await pg.waitForTimeout(400); await save(n + '_p' + i) }
      log.push('ok ' + n);
    } catch (e) { log.push('FAIL ' + n + ' ' + e.message.split('\n')[0]) }
    await ctx.close();
  }
  await br.close(); fs.appendFileSync(path.join(out, 'log.txt'), log.join('\n') + '\n'); console.log(log.filter(x => !x.startsWith('ok')).join('\n'));
})();
