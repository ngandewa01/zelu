// Pictures of the approved People mock (people.html), one per phone, light and dark, at 3x, as drawn (760 tall) and once more
// scrolled by about a screen ("_p1"). Reduced motion, so every part shows its end state.
const { chromium } = require('playwright');
const fs = require('fs');
const NAMES = ['people', 'person', 'settle', 'group', 'empty'];
(async () => {
  fs.mkdirSync('out', { recursive: true });
  const browser = await chromium.launch();
  for (const theme of ['light', 'dark']) {
    const page = await browser.newPage({ viewport: { width: 420, height: 900 }, deviceScaleFactor: 3, reducedMotion: 'reduce' });
    await page.goto('file://' + __dirname + '/people.html#' + theme);
    await page.evaluate(() => document.fonts.ready);
    await page.waitForTimeout(3000);
    await page.addStyleTag({ content: '.bar{display:none !important}' });
    await page.waitForTimeout(300);
    const phones = await page.$$('.phone[data-app]');
    for (let i = 0; i < phones.length; i++) {
      const el = phones[i];
      await el.scrollIntoViewIfNeeded();
      await page.waitForTimeout(200);
      await el.screenshot({ path: `out/${i + 1}-${NAMES[i]}-${theme}.png` });
      // The same phone scrolled down, where its page is longer than the screen.
      const more = await el.evaluate(ph => { const pgs = ph.querySelectorAll('.pg'); const pg = pgs[pgs.length - 1]; if (!pg || pg.scrollHeight <= pg.clientHeight + 4) return false; pg.scrollTop = pg.clientHeight * 0.72; return true; });
      if (more) { await page.waitForTimeout(300); await el.screenshot({ path: `out/${i + 1}-${NAMES[i]}-${theme}_p1.png` }); await el.evaluate(ph => { const pgs = ph.querySelectorAll('.pg'); pgs[pgs.length - 1].scrollTop = 0; }); }
    }
    // The People page with Settled open.
    const first = phones[0];
    await first.evaluate(ph => { const f = ph.querySelector('[data-act="fold"]'); if (f) f.click(); });
    await page.waitForTimeout(600);
    await first.evaluate(ph => { const pgs = ph.querySelectorAll('.pg'); const pg = pgs[pgs.length - 1]; pg.scrollTop = pg.scrollHeight; });
    await page.waitForTimeout(300);
    await first.screenshot({ path: `out/1-people-${theme}_settled.png` });
    await page.close();
  }
  await browser.close();
  console.log(fs.readdirSync('out').join('\n'));
})().catch(e => { console.error(e); process.exit(1); });
