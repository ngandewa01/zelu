// Pictures of the approved plain Settings mock (plain-settings.html), light and dark, at 3x: the top of the page (phone 1),
// the whole page (phone 2), and the budget, time and month sheets open. Reduced motion, so every part shows its end state.
const { chromium } = require('playwright');
const fs = require('fs');
(async () => {
  fs.mkdirSync('out', { recursive: true });
  const browser = await chromium.launch();
  for (const theme of ['light', 'dark']) {
    const page = await browser.newPage({ viewport: { width: 420, height: 900 }, deviceScaleFactor: 3, reducedMotion: 'reduce' });
    await page.goto('file://' + __dirname + '/plain-settings.html#' + theme);
    await page.evaluate(() => document.fonts.ready);
    await page.waitForTimeout(2000);
    const phones = await page.$$('[data-ph]');
    for (let i = 0; i < phones.length; i++) { await phones[i].scrollIntoViewIfNeeded(); await page.waitForTimeout(200); await phones[i].screenshot({ path: `out/plain-${i + 1}-${theme}.png` }); }
    const ph = phones[0];
    for (const [name, sel] of [['budget', '[data-sheet="bud"]'], ['time', '[data-time="2"]'], ['me', '[data-sheet="me"]']]) {
      await ph.$eval(sel, b => b.click()); await page.waitForTimeout(700);
      await ph.screenshot({ path: `out/plain-sheet-${name}-${theme}.png` });
      await ph.$eval('[data-close]', b => b.click()); await page.waitForTimeout(500);
    }
    await page.close();
  }
  await browser.close();
  console.log(fs.readdirSync('out').join('\n'));
})().catch(e => { console.error(e); process.exit(1); });
