// Pictures of the approved split mock (split.html), phones 1 to 4, light and dark, at 3x, as drawn (760 tall).
// Reduced motion, so every part shows its end state. The owner's menu picture (phone 5) is left out of the copy.
const { chromium } = require('playwright');
const fs = require('fs');
const NAMES = ['split-equally', 'split-amounts', 'split-category', 'collected'];
(async () => {
  fs.mkdirSync('out', { recursive: true });
  const browser = await chromium.launch();
  for (const theme of ['light', 'dark']) {
    const page = await browser.newPage({ viewport: { width: 420, height: 900 }, deviceScaleFactor: 3, reducedMotion: 'reduce' });
    await page.goto('file://' + __dirname + '/split.html#' + theme);
    await page.evaluate(() => document.fonts.ready);
    await page.waitForTimeout(3000);
    for (let i = 0; i < 4; i++) {
      const el = await page.$('#s' + (i + 1));
      await el.scrollIntoViewIfNeeded(); await page.waitForTimeout(200);
      await el.screenshot({ path: `out/${i + 1}-${NAMES[i]}-${theme}.png` });
    }
    // Shares, on the first phone.
    const one = await page.$('#s1');
    await one.evaluate(ph => ph.querySelector('[data-m="sh"]').click()); await page.waitForTimeout(400);
    await one.screenshot({ path: `out/1b-split-shares-${theme}.png` });
    await page.close();
  }
  await browser.close();
  console.log(fs.readdirSync('out').join('\n'));
})().catch(e => { console.error(e); process.exit(1); });
