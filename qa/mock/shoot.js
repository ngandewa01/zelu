// Pictures of the approved Settings mock (settings.html), one per phone, light and dark, at 3x: the phone as drawn
// (760 tall) and the same phone opened out to its whole page ("tall"). Reduced motion, so every part shows its end state.
const { chromium } = require('playwright');
const fs = require('fs');
const NAMES = ['settings', 'alerts', 'look', 'backup', 'bank', 'budget', 'categories', 'help'];
(async () => {
  fs.mkdirSync('out', { recursive: true });
  const browser = await chromium.launch();
  for (const theme of ['light', 'dark']) {
    for (const tall of [false, true]) {
      const page = await browser.newPage({ viewport: { width: 420, height: 900 }, deviceScaleFactor: 3, reducedMotion: 'reduce' });
      await page.goto('file://' + __dirname + '/settings.html#' + theme);
      await page.evaluate(() => document.fonts.ready);
      await page.waitForTimeout(2500);
      if (tall) await page.addStyleTag({ content: `
        html, body { height: auto !important; overflow: visible !important; }
        .row { height: auto !important; max-height: none !important; overflow: visible !important; flex-direction: column; }
        .phone { height: auto !important; }
        .scr { position: relative !important; top: 0 !important; margin-top: 28px; overflow: visible !important; }
        .top { position: relative !important; }` });
      await page.addStyleTag({ content: '.pageTheme{display:none !important}' });
      await page.waitForTimeout(400);
      for (let i = 1; i <= 8; i++) {
        const el = await page.$('#p' + i);
        await el.scrollIntoViewIfNeeded();
        await page.waitForTimeout(150);
        await el.screenshot({ path: `out/${i}-${NAMES[i - 1]}-${theme}${tall ? '-tall' : ''}.png` });
      }
      await page.close();
    }
  }
  await browser.close();
  console.log(fs.readdirSync('out').join('\n'));
})().catch(e => { console.error(e); process.exit(1); });
