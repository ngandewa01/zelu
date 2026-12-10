#!/usr/bin/env python3
"""Prepare the phone-screen images that compose-store.py places in the store art.

    python3 docs/store/prepare-screens.py RAW_DIR

RAW_DIR holds sample-data screenshots from a 1440x3168 phone (Menu → Help → Advanced →
Show sample data). Never use real data: names, account digits and balances would be public.

    home.jpg       Home, top (spent card)
    balances.jpg   Home, scrolled to Recent + Accounts
    spend.jpg      Spend, "Where it went"
    category.jpg   Spend, scrolled to By category
    payees.jpg     Payees, top
    regulars.jpg   Payees, scrolled to Regulars
    menu.png       Menu sheet, straight on, as a 1536x2752 mockup (optional)

Each capture loses its status bar and the yellow sample-data banner (rows 0-353); the
store art draws a clean status bar instead. Patterns, Dues and Privacy come from the
first store slides in git history (commit d741c80), 800 px wide.

Writes docs/store/screens/*.png. Content only, no status bar; aspect 1440:2814.
"""
import io
import subprocess
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "docs/store/screens"
RAW = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "docs/store/raw"

CUT = 354            # status bar + sample-data banner in a 1440x3168 capture
NAV_TOP = 2816       # nav bar (border line) in a capture
W, H = 1440, 3168 - CUT
PAPER = (244, 242, 255)
ROBOTO = "/usr/share/fonts/truetype/roboto/unhinted/RobotoTTF/Roboto-{}.ttf"
OLD = "d741c80"      # commit with the first store slides
TRIM_BALANCES = (150, 330)   # rows of balances.jpg (after CUT) holding the spent-card sliver


def capture(name):
    for ext in (".jpg", ".png"):
        p = RAW / (name + ext)
        if p.exists():
            im = Image.open(p).convert("RGB")
            assert im.size == (1440, 3168), f"{p}: expected 1440x3168, got {im.size}"
            return im
    raise SystemExit(f"missing {RAW}/{name}.jpg")


def old_slide(name):
    data = subprocess.run(["git", "-C", str(ROOT), "show", f"{OLD}:docs/store/screenshots/{name}.png"],
                          check=True, capture_output=True).stdout
    # The phone screen in those slides: x 140-940, content from y 596 (below their status strip).
    return Image.open(io.BytesIO(data)).convert("RGB").crop((140, 596, 940, 1920))


def font(weight, size):
    return ImageFont.truetype(ROBOTO.format(weight), size)


# ---------------------------------------------------------------- nav bar ----
SLOT0, SLOT = 32, 344          # nav items: first starts at x=32, each 344 wide
NAV_CY, NAV_R = 96, 48         # icon circle centre (nav-relative y) and icon radius
TABS = ["home", "spend", "payees", "dues"]


def nav_bar(active, caps):
    """1440x352 nav bar with `active` highlighted, built from real captures."""
    navs = {k: caps[k].crop((0, NAV_TOP, 1440, 3168)) for k in ("home", "spend", "payees")}
    bar = navs["home"].copy()
    for i, tab in enumerate(TABS):
        src = "spend" if tab == "home" else "home"          # an inactive copy of each tab
        if tab == active and tab in navs:
            src = tab
        box = (SLOT0 + i * SLOT, 0, SLOT0 + (i + 1) * SLOT, 352)
        bar.paste(navs[src].crop(box), box[:2])
    if active == "dues":
        bar.paste(active_dues(navs["home"]), (SLOT0 + 3 * SLOT, 0))
    return bar


def active_dues(home_nav):
    """Dues tab in its selected state, from the selected Home tab and an unselected Dues icon."""
    sel = home_nav.crop((SLOT0, 0, SLOT0 + SLOT, 352))            # Home, selected
    dues = home_nav.crop((SLOT0 + 3 * SLOT, 0, SLOT0 + 4 * SLOT, 352))  # Dues, unselected
    cx = 204 - SLOT0
    sel_fill = sel.getpixel((cx - 44, NAV_CY))
    off_fill = dues.getpixel((cx - 44, NAV_CY))
    violet = (91, 61, 245)
    px, dp = sel.load(), dues.load()
    lum = lambda c: 0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]
    icon_l = min(lum(dp[x, y]) for x in range(cx - 40, cx + 40) for y in range(NAV_CY - 40, NAV_CY + 40))
    for y in range(NAV_CY - NAV_R, NAV_CY + NAV_R):
        for x in range(cx - NAV_R, cx + NAV_R):
            if (x - cx) ** 2 + (y - NAV_CY) ** 2 > NAV_R ** 2:
                continue
            a = (lum(off_fill) - lum(dp[x, y])) / (lum(off_fill) - icon_l)
            a = max(0.0, min(1.0, a))
            px[x, y] = tuple(round(v * a + f * (1 - a)) for v, f in zip(violet, sel_fill))
    # label: measure the bold "Home", then set "Dues" in the same weight and size
    d = ImageDraw.Draw(sel)
    dark = [(x, y) for y in range(170, 270) for x in range(SLOT) if sum(px[x, y]) < 300]
    top, base = min(y for _, y in dark), max(y for _, y in dark)
    ink = min((px[x, y] for x, y in dark), key=sum)
    d.rectangle((0, 165, SLOT, 275), fill=(255, 255, 255))
    f = font("Bold", round((base - top + 1) / 0.711))
    spacing = 1.5
    w = sum(f.getlength(ch) for ch in "Dues") + spacing * 3
    x = cx - w / 2
    for ch in "Dues":
        d.text((x, base), ch, font=f, fill=ink, anchor="ls")
        x += f.getlength(ch) + spacing
    return sel


# ------------------------------------------------------------- composites ----
def scaled_nav(nav, width):
    return nav.resize((width, round(352 * width / 1440)), Image.LANCZOS)


def stack(width, top_pad, body, nav, fill=PAPER):
    """Screen `width` wide: padding, body (its last row stretched down), nav at the bottom."""
    h = round(H * width / 1440)
    nav = scaled_nav(nav, width)
    out = Image.new("RGB", (width, h), fill)
    out.paste(body, (0, top_pad))
    end = top_pad + body.height
    last = body.crop((0, body.height - 1, width, body.height))
    for y in range(end, h - nav.height):
        out.paste(last, (0, y))
    out.paste(nav, (0, h - nav.height))
    return out


def gesture_pill(im):
    k = im.width / 1440
    d = ImageDraw.Draw(im)
    cy, w, t = im.height - 37 * k, 480 * k, 15 * k
    d.rounded_rectangle((im.width / 2 - w / 2, cy - t / 2, im.width / 2 + w / 2, cy + t / 2),
                        radius=t / 2, fill=(190, 190, 190))


def privacy():
    """Privacy policy sheet: 800 wide. The old slide stops mid-list, so the last bullet,
    the end of the card and the bottom of the sheet are set here in the app's font."""
    src = old_slide("7-privacy").crop((0, 4, 800, 1300))            # drop their dark top rows
    px = src.load()
    for y in range(src.height):                                    # left column was phone edge
        px[0, y] = px[1, y]
    # top corners sat on a grey scrim; put them on the app's paper colour instead
    for x0 in (0, 800 - 60):
        for y in range(60):
            for x in range(x0, x0 + 60):
                c = px[x, y]
                a = max(0.0, min(1.0, (255 - c[1]) / (255 - 97)))
                px[x, y] = tuple(round(p * a + 255 * (1 - a)) for p in PAPER)
    h = round(H * 800 / 1440)
    out = Image.new("RGB", (800, h), (255, 255, 255))
    out.paste(src, (0, 0))
    ss = 3                                                          # supersample the new part
    ext = Image.new("RGB", (800 * ss, (h - src.height) * ss), (255, 255, 255))
    d = ImageDraw.Draw(ext)
    y0 = src.height
    bottom = 1443
    d.rounded_rectangle((50 * ss, -40 * ss, 750 * ss, (bottom - y0) * ss), radius=32 * ss, fill=PAPER)
    f = font("Regular", 32 * ss)
    for i, line in enumerate(["Skips one-time passwords and", "personal chats."]):
        base = (1343 + 60 * i - y0) * ss
        d.text((118 * ss, base), line, font=f, fill=(67, 67, 92), anchor="ls")
    cy = (1343 - 12 - y0) * ss
    d.ellipse((88 * ss, cy - 3.5 * ss, 95 * ss, cy + 3.5 * ss), fill=(91, 61, 245))
    out.paste(ext.resize((800, h - y0), Image.LANCZOS), (0, y0))
    gesture_pill(out)
    return out


def menu():
    """Menu sheet from the straight-on mockup: 703 px wide. Two strips of empty space are
    taken out so the sheet ends after "Bank messages" at a phone's proportions."""
    p = RAW / "menu.png"
    if not p.exists():
        return None
    m = Image.open(p).convert("RGB").crop((417, 0, 1120, 2752))
    parts = [m.crop((0, 732, 703, 1512)), m.crop((0, 1534, 703, 2128))]
    h = round(H * 703 / 1440)
    out = Image.new("RGB", (703, h), (255, 255, 255))
    y = 0
    for part in parts:
        out.paste(part, (0, y))
        y += part.height
    last = out.crop((0, y - 1, 703, y))
    for yy in range(y, h):
        out.paste(last, (0, yy))
    return out


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    caps = {k: capture(k) for k in ("home", "balances", "spend", "category", "payees", "regulars")}
    for k, im in caps.items():
        im = im.crop((0, CUT, 1440, 3168))
        if k == "balances":
            # the scrolled Home shows a sliver of the spent card at the top: take it out and
            # give the space back above the nav bar, where the page ends anyway
            a, b = TRIM_BALANCES
            nav_y = NAV_TOP - CUT
            body = Image.new("RGB", (W, nav_y), PAPER)
            body.paste(im.crop((0, 0, W, a)), (0, 0))
            body.paste(im.crop((0, b, W, nav_y)), (0, a))
            im.paste(body, (0, 0))
        im.save(OUT / f"{k}.png", optimize=True)

    patterns = old_slide("3-patterns")
    stack(800, 24, patterns, nav_bar("spend", caps)).save(OUT / "patterns.png", optimize=True)
    dues = old_slide("5-dues")
    stack(800, 44, dues, nav_bar("dues", caps)).save(OUT / "dues.png", optimize=True)
    privacy().save(OUT / "privacy.png", optimize=True)
    m = menu()
    if m:
        m.save(OUT / "menu.png", optimize=True)
    print("wrote", sorted(p.name for p in OUT.glob("*.png")))


if __name__ == "__main__":
    main()
