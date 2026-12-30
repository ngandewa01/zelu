// Pictures of the Home colour options at a 1080-pixel-wide phone (412 wide at 2.625x), whole page.
import { chromium } from 'playwright-core';
import fs from 'fs';
fs.mkdirSync('out', { recursive: true });
const b = await chromium.launch({ channel: 'chrome' });
for (const f of fs.readdirSync('opts').filter(x => x.endsWith('.html'))) {
  const p = await b.newPage({ viewport: { width: 412, height: 915 }, deviceScaleFactor: 2.625 });
  await p.goto('file://' + process.cwd() + '/opts/' + f); await p.waitForTimeout(2500);
  const h = await p.evaluate(() => { const r = document.body.firstElementChild; const s = [...r.querySelectorAll('*')].reduce((m, e) => Math.max(m, e.getBoundingClientRect().bottom), 0); return [r.scrollHeight, Math.round(s)] });
  console.log(f, 'height', h);
  await p.screenshot({ path: 'out/' + f.replace('.html', '.png'), fullPage: true });
  await p.close();
}
await b.close();
