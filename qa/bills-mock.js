// Pictures of the approved mock's Bills screen in its states, to lay beside the app's. Made-up data only.
const { chromium } = require('playwright-core'); const fs = require('fs'), path = require('path');
const [file, out, W = '360', set = 'all'] = process.argv.slice(2); const w = +W, H = 800;
const open = (name, kind) => `(() => { const b = BILLS_SMS.find(x => x.n.startsWith('${name}')); openBill(b.id, null, '${kind}') })()`;
const click = sel => `document.querySelector(${JSON.stringify(sel)}).click()`;
const chit = (name, act) => `(() => { const b = BILLS_SMS.find(x => x.n.startsWith('${name}')); const e = document.querySelector('[data-act="bchit:' + b.id + ':${act}"]'); e.click() })()`;
const S = { bills_sms: [], nov: [click('[data-act="bmonth:-1"]')], jan: [click('[data-act="bmonth:1"]')], page_gym: [open('Gym', 'bill')], page_late: [open('House', 'bill')], page_paid: [open('Netflix', 'bill')],
  page_card: [open('Credit', 'card')], page_loan: [open('Home loan', 'loan')], hidden: ['document.querySelector("[data-act=hide]") && document.querySelector("[data-act=hide]").click()'],
  remind: [chit('Credit', 'REMIND')], notyet: [chit('House', 'LATER')], paid_one: [chit('House', 'PAID')], pay: [`(() => { const b = BILLS_SMS.find(x => x.n.startsWith('Gym')); document.querySelector('[data-act="bpay:' + b.id + '"]').click() })()`],
  remove_ask: [open('Gym', 'bill'), click('[data-act^="bdel:"]')], edit: [open('Gym', 'bill'), click('[data-act^="bedit:"]')], add_pick: [click('[data-act="badd"]')], add_rent: [click('[data-act="badd"]'), click('[data-act="bpickq:Rent"]')],
  add_days: [click('[data-act="badd"]'), click('[data-act="bpickq:Rent"]'), click('[data-act="bday"]')], all_paid: ['monthItems(0).forEach(it => { if (!it.paid) S.bill.paid[it.b.id] = todayD() }); renderBills({})'],
  bills_new: ['new'], bills_hand: ['hand'] };
(async () => {
  fs.mkdirSync(out, { recursive: true }); const br = await chromium.launch({ channel: 'chrome' }); const log = [];
  const jobs = []; for (const [skin, dark] of [['flick', 0], ['flick', 1], ['chit', 0], ['chit', 1]]) for (const k of Object.keys(S)) {
    if (w != 360 && k != 'bills_sms') continue; if ((skin != 'flick' || dark) && !['bills_sms', 'page_gym', 'page_card'].includes(k)) continue; jobs.push([skin, dark, k]) }
  const run = async ([skin, dark, k]) => {
    const n = [k, skin, dark ? 'dark' : 'light', w].join('_'); const ctx = await br.newContext({ viewport: { width: w, height: H }, deviceScaleFactor: 2 });
    await ctx.addInitScript(s => { try { localStorage.setItem('zelu.skin', s.skin); localStorage.setItem('zelu.dark', s.dark ? '1' : '0') } catch (e) { } }, { skin, dark });
    const pg = await ctx.newPage();
    try {
      await pg.goto('file://' + path.resolve(file)); await pg.waitForLoadState('networkidle').catch(() => {}); await pg.evaluate(() => document.fonts.ready); await pg.waitForTimeout(2000);
      const a = S[k]; if (a[0] == 'new' || a[0] == 'hand') { await pg.evaluate(m => setMode(m), a[0]); await pg.waitForTimeout(1500) }
      await pg.evaluate(() => go('bills')); await pg.waitForTimeout(2600);
      for (const s of a) if (s != 'new' && s != 'hand') { await pg.evaluate(s); await pg.waitForTimeout(1500) }
      const sc = () => pg.evaluate(() => { const o = [...document.querySelectorAll('.ov.open .sheet, .ov.open .pgsh, .ov.open [class*=sh]')].filter(e => e.scrollHeight > e.clientHeight + 6 && /auto|scroll/.test(getComputedStyle(e).overflowY)).pop() || (document.querySelector('.ov.open') ? null : document.querySelector('.screen.active')); window.__o = o; return o ? [o.scrollHeight, o.clientHeight] : [0, 0] });
      const sh = await sc(); await pg.screenshot({ path: path.join(out, n + '.jpg'), type: 'jpeg', quality: 80 }); const maxY = sh[0] - sh[1];
      for (let y = sh[1] - 160, i = 2; maxY > 4 && i < 9; y += sh[1] - 160, i++) { const yy = Math.min(y, maxY); await pg.evaluate(v => { window.__o.scrollTop = v }, yy); await pg.waitForTimeout(700); await pg.screenshot({ path: path.join(out, n + '_p' + i + '.jpg'), type: 'jpeg', quality: 80 }); if (yy >= maxY) break }
      log.push('ok ' + n + ' ' + sh.join('/'));
    } catch (e) { log.push('FAIL ' + n + ' ' + e.message.split('\n')[0]) } await ctx.close();
  };
  await Promise.all([0, 1, 2, 3].map(async () => { while (jobs.length) await run(jobs.shift()) }));
  await br.close(); fs.appendFileSync(path.join(out, 'log.txt'), log.join('\n') + '\n'); console.log(log.join('\n'));
})();
