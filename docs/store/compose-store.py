#!/usr/bin/env python3
"""Build the Google Play store art from the phone screens in docs/store/screens/.

    python3 docs/store/compose-store.py

Writes
    docs/store/screenshots/1-home.png … 8-budgets.png   phone screenshots, 1080x1920
    docs/store/feature-graphic.png                     1024x500
    docs/store/banner-1920x600.png                     wide banner
    docs/store/extra/*.png                             two more screenshots, same style
    docs/store/video/endcard.png                       last frame of the story video

Style: warm cream with a soft lilac disc, a big two-line headline (second line in the app's
violet) and one upright phone with a clean status bar. Screens come from
prepare-screens.py. Needs a Chromium binary (set CHROME to override the path) and Inter.
"""
import base64
import os
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
SCREENS = os.path.join(HERE, 'screens')
OUT = os.path.join(HERE, 'screenshots')
EXTRA = os.path.join(HERE, 'extra')
FEATURE = os.path.join(HERE, 'feature-graphic.png')
BANNER = os.path.join(HERE, 'banner-1920x600.png')
VIDEO = os.path.join(HERE, 'video')
ICON = os.path.join(HERE, 'icon-512.png')
CHROME = os.environ.get('CHROME', '/opt/pw-browsers/chromium-1243/chrome-linux64/chrome')
INTER = '/usr/share/fonts/opentype/inter'

INK, VIOLET, MUTED = '#1B1740', '#5B3DF5', '#5A5680'
CREAM = 'linear-gradient(180deg,#FFF8EF 0%,#FCF2E7 55%,#F8EEE6 100%)'
LILAC = '#ECE8FC'

# file, headline (two lines), screen, side of the lilac disc
SLIDES = [
    ('1-home',     'See where every',    'rupee goes',      'home',     'left'),
    ('2-spend',    'Your monthly spend', 'at a glance',     'spend',    'right'),
    ('3-balances', 'One place for all',  'your balances',   'balances', 'left'),
    ('4-patterns', 'Spot daily',         'spending habits', 'patterns', 'right'),
    ('5-payees',   'Track regulars &',   'monthly payees',  'regulars', 'left'),
    ('6-privacy',  'Private on',         'your phone',      'privacy',  'right'),
    ('7-dues',     'Stay ahead of',      'bills & dues',    'dues',     'left'),
    ('8-budgets',  'Budgets &',          'quick shortcuts', 'menu',     'right'),
]
EXTRAS = [
    ('extra-1-month',    'Your month,',    'as it happens',     'extra-month',    'left'),
    ('extra-2-accounts', 'Every account,', 'and who owes what', 'extra-accounts', 'right'),
]

# Phone at full size: the screen is 636 wide; the content image (no status bar) fills the
# rest of it at 1440:2814, so the whole screen is a phone's 1440:2964.
SW = 636
SB = round(150 * SW / 1440)                  # status bar height
SH = SB + round(2814 * SW / 1440)            # screen height
RIM = 22                                     # frame + black bezel
PW, PH = SW + 2 * RIM, SH + 2 * RIM


def data_uri(path):
    with open(path, 'rb') as f:
        return 'data:image/png;base64,' + base64.b64encode(f.read()).decode()


def screen(name):
    return data_uri(os.path.join(SCREENS, name + '.png'))


def top_colour(name):
    """The paper colour at the top of a screen, for its status bar."""
    try:
        from PIL import Image
        im = Image.open(os.path.join(SCREENS, name + '.png')).convert('RGB')
        r, g, b = im.getpixel((im.width // 2, 2))
        if min(r, g, b) > 235:
            return f'#{r:02X}{g:02X}{b:02X}'
    except Exception:
        pass
    return '#F4F2FF'


FONTS = ''.join(
    f"@font-face{{font-family:'{fam}';font-weight:{w};src:url('file://{INTER}/{file}')}}"
    for fam, w, file in [
        ('Inter Display', 800, 'InterDisplay-ExtraBold.otf'),
        ('Inter Display', 700, 'InterDisplay-Bold.otf'),
        ('Inter', 600, 'Inter-SemiBold.otf'),
        ('Inter', 500, 'Inter-Medium.otf'),
    ])

BASE_CSS = FONTS + f"""
*{{margin:0;padding:0;box-sizing:border-box}}
html,body{{overflow:hidden}}
body{{position:relative;font-family:'Inter',sans-serif;color:{INK};background:{CREAM}}}
.disc{{position:absolute;border-radius:50%;background:{LILAC}}}
.spark{{position:absolute;filter:drop-shadow(0 3px 8px rgba(91,61,245,.18))}}
.phone{{position:absolute;width:{PW}px;height:{PH}px;border-radius:100px;transform-origin:0 0;
  background:linear-gradient(135deg,#77718c 0%,#3d384f 16%,#272334 50%,#3b3650 84%,#6a6480 100%);
  box-shadow:inset 0 0 0 1.5px rgba(255,255,255,.28),0 60px 90px -30px rgba(43,32,110,.42),
             0 22px 40px -18px rgba(43,32,110,.30)}}
.phone .bezel{{position:absolute;inset:6px;border-radius:94px;background:#0B0A10}}
.phone .scr{{position:absolute;left:{RIM}px;top:{RIM}px;width:{SW}px;height:{SH}px;border-radius:76px;
  overflow:hidden;background:#F4F2FF}}
.phone .sb{{position:absolute;left:0;top:0;width:100%;height:{SB}px;display:flex;align-items:center;
  justify-content:space-between;padding:4px 50px 0 54px;font-family:'Roboto','Inter',sans-serif;font-weight:500;
  font-size:23px;color:{INK};letter-spacing:.2px}}
.phone .sb .ic{{display:flex;gap:9px;align-items:center}}
.phone .cam{{position:absolute;left:{SW / 2 - 14}px;top:{SB / 2 - 13}px;width:28px;height:28px;border-radius:50%;
  background:radial-gradient(circle at 38% 36%,#3a3f5c 0 18%,#0b0b12 42%);box-shadow:0 0 0 3px #15141c}}
.phone .content{{position:absolute;left:0;top:{SB}px;width:{SW}px;height:{SH - SB}px;object-fit:cover;object-position:top}}
.phone .glass{{position:absolute;inset:0;border-radius:76px;
  background:linear-gradient(118deg,rgba(255,255,255,.14) 0%,rgba(255,255,255,0) 26%)}}
.phone .btn{{position:absolute;right:-5px;width:7px;border-radius:0 4px 4px 0;
  background:linear-gradient(90deg,#2b2738,#5d5772)}}
.floor{{position:absolute;border-radius:50%;
  background:radial-gradient(closest-side,rgba(43,30,110,.30),rgba(43,30,110,0));filter:blur(6px)}}
"""

ICONS = f"""<span class="ic">
<svg width="24" height="24" viewBox="0 0 24 24"><path d="M2 22h20V2z" fill="{INK}"/></svg>
<svg width="26" height="24" viewBox="0 0 24 24"><path d="M12 21 0 7.5C3.3 4.7 7.5 3 12 3s8.7 1.7 12 4.5z" fill="{INK}"/></svg>
<svg width="16" height="26" viewBox="0 0 12 22"><rect x="3.5" y="0" width="5" height="3" rx="1" fill="{INK}"/>
<rect x="0.8" y="2.6" width="10.4" height="18.6" rx="2.2" fill="none" stroke="{INK}" stroke-width="1.6"/>
<rect x="2.6" y="6.4" width="6.8" height="13" rx="1" fill="{INK}"/></svg></span>"""


def phone(name, left, top, scale=1.0, z=1):
    return f"""<div class="phone" style="left:{left}px;top:{top}px;transform:scale({scale});z-index:{z}">
<div class="bezel"></div>
<div class="btn" style="top:300px;height:96px"></div><div class="btn" style="top:440px;height:170px"></div>
<div class="scr"><div class="sb" style="background:{top_colour(name)}"><span>9:30</span>{ICONS}</div>
<div class="cam"></div><img class="content" src="{screen(name)}"><div class="glass"></div></div></div>"""


def spark(x, y, size, opacity=1.0):
    return (f'<svg class="spark" style="left:{x - size / 2}px;top:{y - size / 2}px;opacity:{opacity}" '
            f'width="{size}" height="{size}" viewBox="0 0 40 40"><path d="M20 0C21.6 12.6 27.4 18.4 40 20'
            f'C27.4 21.6 21.6 27.4 20 40C18.4 27.4 12.6 21.6 0 20C12.6 18.4 18.4 12.6 20 0Z" fill="#FFFFFF"/></svg>')


def page(w, h, css, body):
    return (f'<!doctype html><html><head><meta charset="utf-8"><style>{BASE_CSS}'
            f'html,body{{width:{w}px;height:{h}px}}{css}</style></head><body>{body}</body></html>')


def slide_html(line1, line2, name, side):
    left = (1080 - PW) // 2
    top = 404
    if side == 'left':
        disc = '<div class="disc" style="left:-420px;top:980px;width:1080px;height:1080px"></div>'
        sparks = spark(900, 1600, 58) + spark(968, 1706, 30) + spark(118, 640, 30, .9)
    else:
        disc = '<div class="disc" style="left:440px;top:940px;width:1080px;height:1080px"></div>'
        sparks = spark(176, 1610, 58) + spark(108, 1716, 30) + spark(962, 640, 30, .9)
    css = f"""
h1{{position:absolute;left:40px;right:40px;top:112px;text-align:center;font-family:'Inter Display';
  font-weight:800;font-size:100px;line-height:1.06;letter-spacing:-2.5px}}
h1 span{{color:{VIOLET}}}
.halo{{position:absolute;left:{left - 120}px;top:{top + 120}px;width:{PW + 240}px;height:{PH - 120}px;
  border-radius:50%;background:radial-gradient(closest-side,rgba(255,255,255,.75),rgba(255,255,255,0));}}"""
    body = (disc + '<div class="halo"></div>' + sparks
            + f'<h1>{line1}<br><span>{line2}</span></h1>'
            + f'<div class="floor" style="left:{left + 40}px;top:{top + PH - 40}px;width:{PW - 80}px;height:80px"></div>'
            + phone(name, left, top))
    return page(1080, 1920, css, body)


def brand(css_left, css_top, icon_size, word_size):
    return (f'<div class="brand" style="left:{css_left}px;top:{css_top}px">'
            f'<img src="{data_uri(ICON)}" style="width:{icon_size}px;height:{icon_size}px;border-radius:{icon_size * .23}px">'
            f'<b style="font-size:{word_size}px">Zelu</b></div>')


SHARED_WIDE_CSS = f"""
.brand{{position:absolute;display:flex;align-items:center;gap:18px}}
.brand img{{box-shadow:0 10px 24px -8px rgba(43,30,110,.35)}}
.brand b{{font-family:'Inter Display';font-weight:800;letter-spacing:-1.5px}}
h1{{position:absolute;font-family:'Inter Display';font-weight:800;letter-spacing:-1.6px;line-height:1.06}}
h1 span{{color:{VIOLET}}}
.pills{{position:absolute;display:flex;gap:12px}}
.pills div{{padding:9px 20px;border-radius:999px;background:{LILAC};color:{VIOLET};font-weight:600;
  font-size:20px;letter-spacing:.1px}}
"""


def feature_html():
    k = 0.40
    css = SHARED_WIDE_CSS
    body = ('<div class="disc" style="left:560px;top:40px;width:560px;height:560px"></div>'
            + spark(560, 420, 34) + spark(990, 70, 24, .9)
            + brand(64, 62, 76, 50)
            + f'<h1 style="left:64px;top:176px;font-size:58px">Your bank SMS,<br><span>sorted. Privately.</span></h1>'
            + '<div class="pills" style="left:64px;top:354px"><div>No internet</div><div>No ads</div><div>No login</div></div>'
            + phone('home', 600, 58, k, 1) + phone('spend', 790, 118, k, 2))
    return page(1024, 500, css, body)


def banner_html():
    k = 0.42
    css = SHARED_WIDE_CSS + f".sub{{position:absolute;font-size:26px;font-weight:500;color:{MUTED};line-height:1.4}}"
    body = ('<div class="disc" style="left:1060px;top:-140px;width:900px;height:900px"></div>'
            + spark(1000, 500, 40) + spark(1860, 90, 28, .9)
            + brand(120, 86, 84, 54)
            + '<h1 style="left:120px;top:206px;font-size:76px">See where every<br><span>rupee goes</span></h1>'
            + '<div class="sub" style="left:120px;top:384px">Reads your bank and UPI SMS on your phone.</div>'
            + '<div class="pills" style="left:120px;top:456px"><div>No internet</div><div>No ads</div><div>No login</div></div>'
            + phone('spend', 1090, 92, k, 1) + phone('home', 1370, 52, k, 3) + phone('regulars', 1650, 92, k, 2))
    return page(1920, 600, css, body)


def endcard_html():
    css = f"""
.mark{{position:absolute;left:390px;top:560px;width:300px;height:300px;border-radius:70px;
  box-shadow:0 30px 60px -20px rgba(43,30,110,.45)}}
.word{{position:absolute;left:0;right:0;top:900px;text-align:center;font-family:'Inter Display';font-weight:800;
  font-size:140px;letter-spacing:-4px}}
.tag{{position:absolute;left:0;right:0;top:1110px;text-align:center;font-family:'Inter Display';font-weight:800;
  font-size:76px;line-height:1.08;letter-spacing:-2px}}
.tag span{{color:{VIOLET}}}
.pills{{position:absolute;left:0;right:0;top:1340px;display:flex;justify-content:center;gap:16px}}
.pills div{{padding:14px 30px;border-radius:999px;background:#FFFFFF;color:{VIOLET};font-weight:600;font-size:30px;
  box-shadow:0 8px 20px -10px rgba(43,30,110,.35)}}"""
    body = ('<div class="disc" style="left:-360px;top:1420px;width:1100px;height:1100px"></div>'
            + spark(880, 520, 60) + spark(960, 640, 30) + spark(170, 1620, 44)
            + f'<img class="mark" src="{data_uri(ICON)}"><div class="word">Zelu</div>'
            + '<div class="tag">Your bank SMS,<br><span>sorted. Privately.</span></div>'
            + '<div class="pills"><div>No internet</div><div>No ads</div><div>No login</div></div>')
    return page(1080, 1920, css, body)


def shoot(html, png_path, w, h, build):
    path = os.path.join(build, os.path.basename(png_path) + '.html')
    with open(path, 'w', encoding='utf-8') as f:
        f.write(html)
    if os.path.exists(png_path):
        os.remove(png_path)
    cmd = [CHROME, '--headless', '--no-sandbox', '--disable-gpu', '--hide-scrollbars',
           '--force-device-scale-factor=1', '--allow-file-access-from-files',
           f'--window-size={w},{h}', f'--screenshot={png_path}', 'file://' + path]
    r = subprocess.run(cmd, capture_output=True, text=True, timeout=120)
    if not os.path.exists(png_path):
        sys.exit(f'Chromium did not write {png_path}: {r.stderr[-400:]}')
    print('wrote', os.path.relpath(png_path, HERE))


def main():
    build = tempfile.mkdtemp(prefix='zelu-store-')
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(EXTRA, exist_ok=True)
    for file, l1, l2, name, side in SLIDES:
        shoot(slide_html(l1, l2, name, side), os.path.join(OUT, file + '.png'), 1080, 1920, build)
    for file, l1, l2, name, side in EXTRAS:
        if os.path.exists(os.path.join(SCREENS, name + '.png')):
            shoot(slide_html(l1, l2, name, side), os.path.join(EXTRA, file + '.png'), 1080, 1920, build)
    shoot(feature_html(), FEATURE, 1024, 500, build)
    shoot(banner_html(), BANNER, 1920, 600, build)
    os.makedirs(VIDEO, exist_ok=True)
    shoot(endcard_html(), os.path.join(VIDEO, 'endcard.png'), 1080, 1920, build)


if __name__ == '__main__':
    main()
