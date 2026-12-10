# Play Store graphics for Zelu, rebuilt from the clean phone-screen crops in docs/store/screens/.
#   screenshots/1-home.png ... 7-privacy.png   (1080x1920, Play phone screenshots, in upload order)
#   feature-graphic.png                         (1024x500)
#
# To use real device captures instead: take each screen with sample data on (Menu > Help > Advanced > Show sample
# data), crop to the screen area only (no status bar, no nav bar), and save it over the file of the same name in
# docs/store/screens/. Any width works; the layout scales the image to fit.
#
# Needs Python with Pillow (only for the optional size check) and a Chromium binary. Set CHROME to override the path.
import base64, os, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
SCREENS = os.path.join(HERE, 'screens')
OUT = os.path.join(HERE, 'screenshots')
FEATURE = os.path.join(HERE, 'feature-graphic.png')
BANNER = os.path.join(HERE, 'banner-1920x600.png')
VIDEO = os.path.join(HERE, 'video')
ICON = os.path.join(HERE, 'icon-512.png')
CHROME = os.environ.get('CHROME', '/opt/pw-browsers/chromium-1243/chrome-linux64/chrome')

# Aurora palette, as in app/src/main/java/com/koolicream/zelu/Visuals.kt (light and dark variants).
AURORA_GLOW_DARK = ('radial-gradient(620px 440px at 18% 14%,rgba(91,61,245,.55),rgba(91,61,245,0) 70%),'
                    'radial-gradient(560px 420px at 92% 78%,rgba(28,200,238,.36),rgba(28,200,238,0) 70%)')
AURORA_GLOW_BRIGHT = ('radial-gradient(620px 440px at 16% 10%,rgba(255,255,255,.28),rgba(255,255,255,0) 70%),'
                      'radial-gradient(560px 420px at 90% 88%,rgba(255,255,255,.22),rgba(255,255,255,0) 70%)')
AURORA_GLOW_LIGHT = ('radial-gradient(620px 440px at 14% 12%,rgba(91,61,245,.22),rgba(91,61,245,0) 70%),'
                     'radial-gradient(560px 420px at 92% 80%,rgba(28,200,238,.26),rgba(28,200,238,0) 70%)')
DARK = dict(bg='linear-gradient(160deg,#6D4DFF 0%,#5B3DF5 45%,#1CC8EE 100%)', aurora=AURORA_GLOW_BRIGHT,
            ink='#FFFFFF', accent='#E6E0FF', span='linear-gradient(90deg,#FFFFFF,#CFF8FF)',
            chip_bg='#FFFFFF', chip_ink='#1B1740', line='#FFFFFF',
            sub='#EEEBFF', glow='rgba(255,255,255,.35)', edge='rgba(255,255,255,.9)', dot='#FFFFFF')
SAND = dict(bg='linear-gradient(172deg,#FFFFFF 0%,#F4F2FF 55%,#E0DCF7 100%)', aurora=AURORA_GLOW_LIGHT,
            ink='#1B1740', accent='#5B3DF5', span='linear-gradient(90deg,#5B3DF5,#1CC8EE)',
            chip_bg='#1B1740', chip_ink='#FFFFFF', line='#5B3DF5', sub='#545078',
            glow='rgba(91,61,245,.28)', edge='rgba(91,61,245,.85)', dot='#5B3DF5')

SLIDES = [
    # file, eyebrow, headline (plain, accent), screen, layout, theme, chip, bullets
    dict(file='1-home', eyebrow='Automatic', head=('Every rupee, tracked', 'from your bank SMS'), screen='home',
         layout='device', theme=DARK, chip='₹50,204 spent this month',
         ),
    dict(file='2-spend', eyebrow='See your money', head=('See where your', 'money goes'), screen='spend',
         layout='device', theme=SAND),
    dict(file='3-patterns', eyebrow='Patterns', head=('Know your', 'spending habits'), screen='patterns',
         layout='device', short=True, theme=DARK, chip=None,
         bullets=['Your heaviest day of the week',
                  'Your busiest time of day',
                  'A calendar of daily spend']),
    dict(file='4-cards', eyebrow='Accounts & cards', head=('Every account and', 'card in one place'), screen='cards',
         layout='device', theme=SAND, chip='HDFC ≈ ₹1,41,225 estimated',
         ),
    dict(file='5-dues', eyebrow='Bills & EMIs', head=('Bills and EMIs', 'before they’re due'), screen='dues', fit='width',
         layout='device', theme=DARK),
    dict(file='6-payees', eyebrow='Payees', head=('Who you pay,', 'at a glance'), screen='payees',
         layout='device', theme=SAND),
    dict(file='7-privacy', eyebrow='Private by design', head=('No internet. No ads.', 'Stays on your phone.'),
         screen='privacy', fit='width', layout='device', theme=DARK),
]

def data_uri(path):
    with open(path, 'rb') as f:
        return 'data:image/png;base64,' + base64.b64encode(f.read()).decode()

def esc(s):
    return s.replace('&', '&amp;').replace('<', '&lt;')

BASE_CSS = """
*{box-sizing:border-box}
html,body{margin:0;overflow:hidden}
body{font-family:Inter,sans-serif;position:relative}
"""

PHONE_RATIO = 0.462  # screen width / height of a modern phone (about 1080 x 2340)

def slide_html(s):
    t = s['theme']
    img = data_uri(os.path.join(SCREENS, s['screen'] + '.png'))
    head1, head2 = s['head']
    short = s.get('short', False)
    if short:   # screen content is shorter than a phone: keep its true proportion, top-aligned on the app's lilac
        sw, sh, top = 392, 848, 452
        screen = f'<div class="scr" style="width:{sw}px;height:{sh}px;background:#F4F2FF"><img src="{img}" style="width:{sw}px;height:auto"></div>'
        pad, radius_out = 14, 66
        left = (1080 - (sw + 2 * pad)) // 2
    else:
        sw, sh, top = 548, 1186, 470
        if s.get('fit') == 'width':
            screen = f'<div class="scr" style="width:{sw}px;height:{sh}px;background:#F4F2FF"><img src="{img}" style="width:{sw}px;height:auto"></div>'
        else:
            screen = f'<div class="scr" style="width:{sw}px;height:{sh}px;background:#F4F2FF"><img src="{img}" style="width:{sw}px;height:{sh}px;object-fit:cover;object-position:top center"></div>'
        pad, radius_out = 16, 84
        left = (1080 - (sw + 2 * pad)) // 2
    dev_h = sh + 2 * pad
    parts = [f"""<!doctype html><html><head><meta charset="utf-8"><style>{BASE_CSS}
html,body{{width:1080px;height:1920px}}
body{{background:{t['bg']};color:{t['ink']}}}
.glow{{position:absolute;inset:0;background:{t['aurora']}}}
.rib{{position:absolute;border-radius:50%;filter:blur(64px)}}
.rib.a{{width:1100px;height:340px;left:-300px;top:330px;transform:rotate(-8deg);
  background:linear-gradient(90deg,rgba(91,61,245,0),rgba(91,61,245,.5),rgba(28,200,238,.32),rgba(28,200,238,0))}}
.rib.b{{width:900px;height:260px;left:340px;top:1240px;transform:rotate(-12deg);
  background:linear-gradient(90deg,rgba(28,200,238,0),rgba(28,200,238,.28),rgba(91,61,245,.36),rgba(91,61,245,0))}}
.eyebrow{{position:absolute;top:118px;left:0;right:0;text-align:center;font-size:30px;font-weight:700;letter-spacing:7px;
  text-transform:uppercase;color:{t['accent']}}}
h1{{position:absolute;top:168px;left:40px;right:40px;margin:0;text-align:center;font-size:84px;line-height:1.06;
  font-weight:800;letter-spacing:-2.6px}}
h1 span{{background:{t['span']};-webkit-background-clip:text;background-clip:text;color:transparent}}
.phone{{position:absolute;left:{left}px;top:{top}px;width:{sw + 2 * pad}px;height:{dev_h}px;padding:{pad}px;
  border-radius:{radius_out}px;background:#0E0C0B;
  box-shadow:0 0 0 3px #2A2760,0 50px 110px rgba(0,0,0,.42)}}
.scr{{border-radius:{radius_out - pad}px;overflow:hidden;position:relative}}
.scr img{{display:block}}
.card{{position:absolute;border-radius:58px;overflow:hidden;
  box-shadow:0 0 0 2px {t['edge']},0 0 80px {t['glow']},0 44px 100px rgba(0,0,0,.38)}}
.chip{{position:absolute;padding:24px 40px;border-radius:999px;font-size:36px;font-weight:700;letter-spacing:-.4px;
  background:{t['chip_bg']};color:{t['chip_ink']};box-shadow:0 18px 40px rgba(0,0,0,.28);white-space:nowrap}}
.bullets{{position:absolute;left:150px;right:150px;display:flex;flex-direction:column;gap:30px}}
.bullet{{display:flex;align-items:center;gap:26px;font-size:38px;font-weight:500;line-height:1.25;color:{t['ink']}}}
.bullet i{{flex:none;width:18px;height:18px;border-radius:50%;background:{t['accent']}}}
.footer{{position:absolute;bottom:72px;left:0;right:0;display:flex;justify-content:center;align-items:center;gap:20px;
  font-size:32px;font-weight:700;color:{t['ink']};opacity:.9}}
.footer img{{width:60px;height:60px;border-radius:15px}}
.footer span{{font-weight:500;color:{t['sub']}}}
</style></head><body>
<div class="glow"></div>
<div class="rib a"></div><div class="rib b"></div>
<div class="eyebrow">{esc(s['eyebrow'])}</div>
<h1>{esc(head1)}<br><span>{esc(head2)}</span></h1>
<div class="phone">{screen}</div>
"""]
    if s.get('chip'):
        cy = (top + dev_h - 90) if short else 1230
        parts.append(f'<div class="chip" style="left:120px;top:{cy}px">{esc(s["chip"])}</div>')
    if s.get('bullets'):
        rows = ''.join(f'<div class="bullet"><i></i><span>{esc(b)}</span></div>' for b in s['bullets'])
        parts.append(f'<div class="bullets" style="top:{top + dev_h + 70}px">{rows}</div>')
    parts.append(f'<div class="footer"><img src="{data_uri(ICON)}"><span>Zelu · Expense Tracker</span></div>')
    parts.append('</body></html>')
    return ''.join(parts)

def feature_html():
    icon = data_uri(ICON)
    shot_spend = data_uri(os.path.join(SCREENS, 'spend.png'))
    shot_dues = data_uri(os.path.join(SCREENS, 'payees.png'))
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>{BASE_CSS}
html,body{{width:1024px;height:500px}}
body{{background:linear-gradient(160deg,#6D4DFF 0%,#5B3DF5 45%,#1CC8EE 100%);color:#FFFFFF}}
.glow{{position:absolute;inset:0;background:{AURORA_GLOW_BRIGHT}}}
.rib{{position:absolute;border-radius:50%;filter:blur(64px)}}
.rib.a{{background:linear-gradient(90deg,rgba(255,255,255,0),rgba(255,255,255,.3),rgba(255,255,255,.12),rgba(255,255,255,0));transform:rotate(-8deg)}}
.mark{{position:absolute;left:72px;top:112px;width:112px;height:112px;border-radius:26px;box-shadow:0 14px 34px rgba(0,0,0,.35)}}
.word{{position:absolute;left:204px;top:110px;font-size:92px;font-weight:800;letter-spacing:-3px;line-height:1;color:#FFFFFF}}
.tag{{position:absolute;left:72px;top:262px;font-size:54px;font-weight:800;letter-spacing:-1.6px;line-height:1.08}}
.tag span{{color:#E6FBFF}}
.pills{{position:absolute;left:72px;top:404px;display:flex;gap:14px}}
.pills div{{padding:11px 24px;border-radius:999px;border:2px solid rgba(255,255,255,.85);font-size:25px;font-weight:600;color:#FFFFFF}}
.fdev{{position:absolute;width:250px;padding:12px;border-radius:50px;background:#0E0C0B;
  box-shadow:0 0 0 3px #2A2760,0 30px 70px rgba(0,0,0,.5)}}
.fdev img{{display:block;width:226px;height:489px;object-fit:cover;object-position:top;border-radius:40px}}
</style></head><body>
<div class="glow"></div>
<div class="rib a" style="left:-200px;top:60px;width:900px;height:300px"></div>
<img class="mark" src="{icon}">
<div class="word">Zelu</div>
<div class="tag">Your bank SMS,<br><span>sorted. Privately.</span></div>
<div class="pills"><div>No internet</div><div>No ads</div><div>No login</div></div>
<div class="fdev" style="left:618px;top:70px;z-index:1"><img src="{shot_spend}"></div>
<div class="fdev" style="left:768px;top:70px;z-index:2"><img src="{shot_dues}"></div>
</body></html>"""

def banner_html():
    icon = data_uri(ICON)
    shot_spend = data_uri(os.path.join(SCREENS, 'spend.png'))
    shot_payees = data_uri(os.path.join(SCREENS, 'payees.png'))
    shot_home = data_uri(os.path.join(SCREENS, 'home.png'))
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>{BASE_CSS}
html,body{{width:1920px;height:600px}}
body{{background:linear-gradient(160deg,#6D4DFF 0%,#5B3DF5 45%,#1CC8EE 100%);color:#FFFFFF}}
.glow{{position:absolute;inset:0;background:{AURORA_GLOW_BRIGHT}}}
.rib{{position:absolute;border-radius:50%;filter:blur(72px);background:linear-gradient(90deg,rgba(255,255,255,0),rgba(255,255,255,.3),rgba(255,255,255,.12),rgba(255,255,255,0))}}
.mark{{position:absolute;left:120px;top:150px;width:124px;height:124px;border-radius:28px;box-shadow:0 14px 34px rgba(0,0,0,.18)}}
.word{{position:absolute;left:272px;top:146px;font-size:104px;font-weight:800;letter-spacing:-3px;line-height:1}}
.tag{{position:absolute;left:120px;top:318px;font-size:64px;font-weight:800;letter-spacing:-1.8px;line-height:1.1}}
.tag span{{color:#E6FBFF}}
.pills{{position:absolute;left:120px;top:478px;display:flex;gap:16px}}
.pills div{{padding:12px 28px;border-radius:999px;border:2px solid rgba(255,255,255,.85);font-size:27px;font-weight:600}}
.fdev{{position:absolute;width:270px;padding:13px;border-radius:54px;background:#0E0C0B;box-shadow:0 0 0 3px #2A2760,0 30px 70px rgba(0,0,0,.25)}}
.fdev img{{display:block;width:244px;height:528px;object-fit:cover;object-position:top;border-radius:42px}}
</style></head><body>
<div class="glow"></div>
<div class="rib" style="left:700px;top:-200px;width:1300px;height:380px;transform:rotate(-8deg)"></div>
<img class="mark" src="{icon}">
<div class="word">Zelu</div>
<div class="tag">Your bank SMS,<br><span>sorted. Privately.</span></div>
<div class="pills"><div>No internet</div><div>No ads</div><div>No login</div></div>
<div class="fdev" style="left:1040px;top:60px;z-index:1"><img src="{shot_home}"></div>
<div class="fdev" style="left:1250px;top:90px;z-index:2"><img src="{shot_spend}"></div>
<div class="fdev" style="left:1460px;top:120px;z-index:3"><img src="{shot_payees}"></div>
</body></html>"""

def endcard_html():
    icon = data_uri(ICON)
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>{BASE_CSS}
html,body{{width:1080px;height:1920px}}
body{{background:linear-gradient(160deg,#6D4DFF 0%,#5B3DF5 45%,#1CC8EE 100%);color:#FFFFFF}}
.glow{{position:absolute;inset:0;background:{AURORA_GLOW_BRIGHT}}}
.mark{{position:absolute;left:340px;top:640px;width:400px;height:400px;border-radius:92px;box-shadow:0 30px 80px rgba(0,0,0,.2)}}
.word{{position:absolute;left:0;right:0;top:1100px;text-align:center;font-size:150px;font-weight:800;letter-spacing:-5px}}
.sub{{position:absolute;left:0;right:0;top:1290px;text-align:center;font-size:44px;font-weight:600;color:#E6FBFF;letter-spacing:.5px}}
.tag{{position:absolute;left:0;right:0;top:1410px;text-align:center;font-size:64px;font-weight:800;letter-spacing:-1.8px;line-height:1.1}}
.pills{{position:absolute;left:0;right:0;top:1640px;display:flex;justify-content:center;gap:18px}}
.pills div{{padding:14px 30px;border-radius:999px;border:2px solid rgba(255,255,255,.85);font-size:30px;font-weight:600}}
</style></head><body>
<div class="glow"></div>
<img class="mark" src="{icon}">
<div class="word">Zelu</div>
<div class="sub">Expense Tracker</div>
<div class="tag">Your bank SMS,<br><span style="color:#E6FBFF">sorted. Privately.</span></div>
<div class="pills"><div>No internet</div><div>No ads</div><div>No login</div></div>
</body></html>"""

def shoot(html_path, png_path, w, h):
    cmd = [CHROME, '--headless', '--no-sandbox', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1',
           '--default-background-color=00000000', f'--window-size={w},{h}', f'--screenshot={png_path}',
           'file://' + html_path]
    r = subprocess.run(cmd, capture_output=True, text=True, timeout=120)
    if not os.path.exists(png_path):
        sys.exit(f'Chromium did not write {png_path}: {r.stderr[-400:]}')

def main():
    os.makedirs(OUT, exist_ok=True)
    build = tempfile.mkdtemp(prefix='zelu-store-')
    for s in SLIDES:
        html = os.path.join(build, s['file'] + '.html')
        with open(html, 'w', encoding='utf-8') as f:
            f.write(slide_html(s))
        shoot(html, os.path.join(OUT, s['file'] + '.png'), 1080, 1920)
        print('wrote', os.path.join(OUT, s['file'] + '.png'))
    html = os.path.join(build, 'feature.html')
    with open(html, 'w', encoding='utf-8') as f:
        f.write(feature_html())
    shoot(html, FEATURE, 1024, 500)
    print('wrote', FEATURE)
    html = os.path.join(build, 'banner.html')
    with open(html, 'w', encoding='utf-8') as f:
        f.write(banner_html())
    shoot(html, BANNER, 1920, 600)
    print('wrote', BANNER)
    os.makedirs(VIDEO, exist_ok=True)
    html = os.path.join(build, 'endcard.html')
    with open(html, 'w', encoding='utf-8') as f:
        f.write(endcard_html())
    shoot(html, os.path.join(VIDEO, 'endcard.png'), 1080, 1920)
    print('wrote', os.path.join(VIDEO, 'endcard.png'))

if __name__ == '__main__':
    main()
