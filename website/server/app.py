"""CandyOS website and bug-report inbox.

One small FastAPI app, run in Docker on the homelab behind candyos.raidenbrundin.com:

  /                 the CandyOS site: what it is, downloads for each phone (read from
                    the OTA feeds on GitHub), install guides, changelog
  /api/report       POST - the Bug Reporter app on the phone sends reports here
  /admin            the report inbox, behind a password (CANDYOS_ADMIN_PASSWORD)

Reports are kept in SQLite under /data. Logs are scrubbed of tokens and
passwords on the phone before sending, and again here before they are stored.
"""

import base64
import html
import json
import os
import re
import secrets
import sqlite3
import time
import urllib.request
from collections import defaultdict, deque
from pathlib import Path

from fastapi import Depends, FastAPI, HTTPException, Request
from fastapi.responses import HTMLResponse, JSONResponse, Response
from fastapi.security import HTTPBasic, HTTPBasicCredentials
from fastapi.staticfiles import StaticFiles

REPO = "Raidenplays/candyos-Continued"
FEED_URL = "https://raw.githubusercontent.com/" + REPO + "/ota/{device}.json"
DEVICES = {
    "FP4": {"name": "Fairphone 4", "maker": "Fairphone", "guide": "install-fp4.md",
            "recovery": "recovery.img",
            "maintainer": "ItsRaiden",
            "products": ["FP4"],
            "flash": [{"file": "dtbo.img", "partition": "dtbo"},
                      {"file": "recovery.img", "partition": "recovery"}],},
    "bluejay": {"name": "Pixel 6a", "maker": "Google", "guide": "install-bluejay.md",
                "recovery": "vendor_boot.img",
            "maintainer": "ItsRaiden",
            "products": ["bluejay"],
            "flash": [{"file": "boot.img", "partition": "boot"},
                      {"file": "dtbo.img", "partition": "dtbo"},
                      {"file": "-", "partition": "reboot-bootloader"},
                      {"file": "vendor_boot.img", "partition": "vendor_boot"}],},
    "rav": {"name": "moto g8", "maker": "Motorola", "guide": "install-rav.md",
            "recovery": "recovery.img",
            "maintainer": "None (test build)",
            "products": ["rav"],
            "flash": [{"file": "dtbo.img", "partition": "dtbo"},
                      {"file": "recovery.img", "partition": "recovery_a"},
                      {"file": "recovery.img", "partition": "recovery_b"}],
            # First install from stock only: make both slots' firmware match
            # (LineageOS's copy-partitions zip), or booting the other slot can brick it.
            "preinstall": {"file_label": "copy-partitions-<date>-signed.zip",
                           "after": "On the phone, tap Advanced > Reboot to recovery, "
                                    "then carry on."},},
    "aston": {"name": "OnePlus 12R", "maker": "OnePlus", "guide": "install-aston.md",
              "recovery": "recovery.img",
            "maintainer": "ItsRaiden",
            "products": ["aston"],
            # Flashing follows LineageOS's OnePlus 12R guide; the installer does the sideload.
            "flash": [],},
}

DATA = Path(os.environ.get("CANDYOS_DATA", "/data"))
SITE = Path(__file__).with_name("site")
ADMIN_PASSWORD = os.environ.get("CANDYOS_ADMIN_PASSWORD", "")

MAX_BODY = 6 * 1024 * 1024          # whole request
MAX_TEXT = 4000                      # description / steps
MAX_LOGS = 512 * 1024                # scrubbed logs
MAX_SCREENSHOT = 4 * 1024 * 1024     # decoded bytes
REPORTS_PER_HOUR = 6                 # per address

app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)
security = HTTPBasic()
app.mount("/static", StaticFiles(directory=SITE / "static"), name="static")


# --- storage -------------------------------------------------------------------------

def db():
    DATA.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(DATA / "reports.db")
    conn.row_factory = sqlite3.Row
    conn.execute("""CREATE TABLE IF NOT EXISTS reports (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        received INTEGER NOT NULL,
        status TEXT NOT NULL DEFAULT 'new',
        device TEXT, model TEXT, build TEXT, android TEXT, patch TEXT,
        title TEXT, description TEXT, steps TEXT, contact TEXT,
        info TEXT, logs TEXT, screenshot BLOB)""")
    conn.execute("""CREATE TABLE IF NOT EXISTS downloads (
        file TEXT PRIMARY KEY, device TEXT NOT NULL, build INTEGER,
        count INTEGER NOT NULL DEFAULT 0, seen INTEGER NOT NULL)""")
    return conn


# --- scrubbing (the phone scrubs first; this is the second pass) ----------------------

_SCRUB = [
    # key=value / key: value pairs whose value is a secret
    (re.compile(r"(?i)\b(token|oauth2?|auth|authorization|password|passwd|pwd|secret|"
                r"session|cookie|sid|lsid|apikey|api_key|bearer|refresh_token|"
                r"access_token|Email|androidId|imei|meid|iccid|imsi)\b(\s*[=:]\s*)"
                r"(\"[^\"]*\"|'[^']*'|[^\s,;&}\]]+)"), r"\1\2[removed]"),
    (re.compile(r"(?i)\bBearer\s+[A-Za-z0-9._~+/=-]+"), "Bearer [removed]"),
    (re.compile(r"\bya29\.[A-Za-z0-9._-]+"), "[removed]"),           # Google access tokens
    (re.compile(r"\b1//[A-Za-z0-9._-]{20,}"), "[removed]"),          # Google refresh tokens
    (re.compile(r"\baas_et/[A-Za-z0-9._-]+"), "[removed]"),          # Google master tokens
    (re.compile(r"\beyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]+"), "[removed]"),
    (re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"), "[email removed]"),
    # phone numbers (+1 902 555 0123, (902) 555-0123) and long IDs (IMEI, ICCID); log
    # columns like "3673  3673" and timestamps don't match
    (re.compile(r"(?<![\w.:])\+?\d{0,3}[ -]?\(?\d{3}\)?[ -]\d{3}[ -]\d{4}(?![\w.:])"),
     "[number removed]"),
    (re.compile(r"(?<![\w.])\d{14,20}(?![\w.])"), "[number removed]"),
]


def scrub(text: str) -> str:
    for pattern, repl in _SCRUB:
        text = pattern.sub(repl, text)
    return text


def clip(value, limit=MAX_TEXT) -> str:
    return str(value or "")[:limit]


# --- reports from phones -------------------------------------------------------------

_recent = defaultdict(deque)


def rate_limited(addr: str) -> bool:
    now = time.time()
    q = _recent[addr]
    while q and now - q[0] > 3600:
        q.popleft()
    if len(q) >= REPORTS_PER_HOUR:
        return True
    q.append(now)
    return False


@app.post("/api/report")
async def report(request: Request):
    if int(request.headers.get("content-length") or 0) > MAX_BODY:
        raise HTTPException(413, "report too large")
    body = await request.body()
    if len(body) > MAX_BODY:
        raise HTTPException(413, "report too large")
    addr = request.headers.get("x-forwarded-for", request.client.host).split(",")[0].strip()
    if rate_limited(addr):
        raise HTTPException(429, "too many reports, try again later")
    try:
        r = json.loads(body)
    except ValueError:
        raise HTTPException(400, "not JSON")
    if not isinstance(r, dict) or not clip(r.get("description")).strip():
        raise HTTPException(400, "a description is needed")

    shot = None
    if r.get("screenshot"):
        try:
            shot = base64.b64decode(r["screenshot"], validate=True)
        except (ValueError, TypeError):
            raise HTTPException(400, "bad screenshot")
        if len(shot) > MAX_SCREENSHOT or not (shot[:8] == b"\x89PNG\r\n\x1a\n"
                                              or shot[:3] == b"\xff\xd8\xff"):
            raise HTTPException(400, "screenshot must be a PNG or JPEG under 4 MB")

    info = r.get("info") if isinstance(r.get("info"), dict) else {}
    with db() as conn:
        cur = conn.execute(
            "INSERT INTO reports (received, device, model, build, android, patch, title,"
            " description, steps, contact, info, logs, screenshot)"
            " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
            (int(time.time()), clip(r.get("device"), 40), clip(r.get("model"), 80),
             clip(r.get("build"), 120), clip(r.get("android"), 20), clip(r.get("patch"), 20),
             scrub(clip(r.get("title"), 140)), scrub(clip(r.get("description"))),
             scrub(clip(r.get("steps"))), clip(r.get("contact"), 200),
             scrub(json.dumps(info)[:20000]), scrub(clip(r.get("logs"), MAX_LOGS)), shot))
    return JSONResponse({"id": cur.lastrowid})


# --- the inbox ----------------------------------------------------------------------

def admin(creds: HTTPBasicCredentials = Depends(security)):
    ok = ADMIN_PASSWORD and secrets.compare_digest(creds.password.encode(),
                                                   ADMIN_PASSWORD.encode())
    if not ok:
        raise HTTPException(401, headers={"WWW-Authenticate": "Basic"})


def page(title: str, body: str, home: bool = False, portal: bool = False) -> HTMLResponse:
    tpl = (SITE / "page.html").read_text()
    cls = "home" if home else ("portal-page" if portal else "inner")
    sub = "downloads" if portal else ""
    return HTMLResponse(tpl.replace("{{title}}", html.escape(title)).replace("{{body}}", body)
                        .replace("{{class}}", cls).replace("{{sub}}", sub))


@app.get("/admin", dependencies=[Depends(admin)])
def inbox(status: str = "new"):
    with db() as conn:
        rows = conn.execute("SELECT id, received, status, device, build, title, description"
                            " FROM reports WHERE status = ? ORDER BY id DESC LIMIT 500",
                            (status,)).fetchall()
        counts = dict(conn.execute("SELECT status, COUNT(*) FROM reports GROUP BY status"))
    tabs = " ".join(f'<a class="tab{" on" if s == status else ""}" href="/admin?status={s}">'
                    f'{s} ({counts.get(s, 0)})</a>' for s in ("new", "seen", "fixed", "closed"))
    items = "".join(
        f'<a class="row" href="/admin/report/{x["id"]}"><b>#{x["id"]}</b> '
        f'<span class="dev">{html.escape(x["device"] or "?")}</span> '
        f'{html.escape(x["title"] or x["description"][:80])}'
        f'<span class="when"><time class="local" data-ts="{int(x["received"])}">'
        f'{time.strftime("%b %d %H:%M", time.gmtime(x["received"]))} UTC</time>'
        f' · {html.escape(x["build"] or "")}</span></a>' for x in rows)
    return page("Bug reports", f'<div class="content"><h1 class="thin">Bug reports</h1>'
                               f'<p>{tabs}</p>{items or "<p>Nothing here.</p>"}</div>')


@app.get("/admin/report/{rid}", dependencies=[Depends(admin)])
def show(rid: int):
    with db() as conn:
        x = conn.execute("SELECT * FROM reports WHERE id = ?", (rid,)).fetchone()
    if not x:
        raise HTTPException(404)
    e = lambda v: html.escape(v or "")
    info = json.loads(x["info"] or "{}")
    facts = "".join(f"<tr><th>{e(k)}</th><td>{e(str(v))}</td></tr>" for k, v in
                    [("Phone", f'{x["model"]} ({x["device"]})'), ("CandyOS build", x["build"]),
                     ("Android", x["android"]), ("Security patch", x["patch"]),
                     ("Contact", x["contact"])] +
                    sorted((k, v) for k, v in info.items()
                           if k not in ("Android", "Security patch", "CandyOS build"))
                    if v not in (None, ""))
    shot = (f'<p><img class="shot" src="/admin/report/{rid}/screenshot"></p>'
            if x["screenshot"] else "")
    buttons = "".join(f'<form method="post" action="/admin/report/{rid}/status/{s}">'
                      f'<button>Mark {s}</button></form>' for s in ("seen", "fixed", "closed"))
    return page(f"Report #{rid}", f'''<div class="content"><p><a href="/admin">&larr; Inbox</a></p>
<h1>#{rid} {e(x["title"])}</h1><p class="when">status: {e(x["status"])}</p>
<div class="actions">{buttons}</div>
<h2>What happened</h2><pre class="text">{e(x["description"])}</pre>
<h2>Steps</h2><pre class="text">{e(x["steps"])}</pre>
<h2>Phone</h2><table>{facts}</table>{shot}
<h2>Logs</h2><pre class="logs">{e(x["logs"])}</pre></div>''')


@app.get("/admin/report/{rid}/screenshot", dependencies=[Depends(admin)])
def screenshot(rid: int):
    with db() as conn:
        x = conn.execute("SELECT screenshot FROM reports WHERE id = ?", (rid,)).fetchone()
    if not x or not x["screenshot"]:
        raise HTTPException(404)
    kind = "image/png" if x["screenshot"][:4] == b"\x89PNG" else "image/jpeg"
    return Response(x["screenshot"], media_type=kind)


@app.post("/admin/report/{rid}/status/{status}", dependencies=[Depends(admin)])
def set_status(rid: int, status: str):
    if status not in ("new", "seen", "fixed", "closed"):
        raise HTTPException(400)
    with db() as conn:
        conn.execute("UPDATE reports SET status = ? WHERE id = ?", (status, rid))
    return HTMLResponse(status_code=303, headers={"Location": f"/admin/report/{rid}"})


# --- the public site ----------------------------------------------------------------

_feeds = {}


def feed(device: str, branch: str = "nightly"):
    """The newest build on a branch: ota/<device>.json (nightly) or
    ota/<device>-stable.json (stable, promoted nightlies), cached 10 min."""
    name = device if branch == "nightly" else f"{device}-stable"
    cached = _feeds.get(name)
    if cached and time.time() - cached[0] < 600:
        return cached[1]
    build = None
    try:
        with urllib.request.urlopen(FEED_URL.format(device=name), timeout=10) as resp:
            entries = json.load(resp)
        if entries:
            e = max(entries, key=lambda x: x.get("datetime", 0))
            f = e["files"][0]
            build = {"file": f["filename"], "url": f["url"], "sha256": f.get("sha256", ""),
                     "size": f["size"], "date": e.get("datetime", 0)}
    except (OSError, ValueError, KeyError, IndexError):
        pass
    _feeds[name] = (time.time(), build)
    return build


_counts_at = 0


def _zip_device(name):
    """candyos-36-20270101-FP4.zip -> ("FP4", 36)"""
    m = re.fullmatch(r"candyos-(\d+)-\d{8}-(\w+)\.zip", name)
    return (m.group(2), int(m.group(1))) if m else (None, None)


def refresh_downloads():
    """Download counts from GitHub (cached 10 min), kept in the database.

    GitHub counts every fetch of a release file: downloads from this site and the
    phones' OTA updates (the Updater downloads the same file). Old releases are
    deleted to save space, so each build's last count is kept here and survives that.
    """
    global _counts_at
    if time.time() - _counts_at < 600:
        return
    _counts_at = time.time()
    try:
        req = urllib.request.Request(f"https://api.github.com/repos/{REPO}/releases?per_page=100",
                                     headers={"Accept": "application/vnd.github+json",
                                              "User-Agent": "candyos.net"})
        with urllib.request.urlopen(req, timeout=10) as resp:
            releases = json.load(resp)
    except (OSError, ValueError):
        return
    with db() as conn:
        for rel in releases:
            for a in rel.get("assets", []):
                dev, num = _zip_device(a.get("name", ""))
                if not dev:
                    continue
                conn.execute("""INSERT INTO downloads (file, device, build, count, seen)
                    VALUES (?, ?, ?, ?, ?) ON CONFLICT(file) DO UPDATE SET
                    count = max(count, excluded.count), seen = excluded.seen""",
                             (a["name"], dev, num, int(a.get("download_count", 0)), int(time.time())))


def download_stats(device):
    """(downloads per file, all-time total) for one phone."""
    refresh_downloads()
    with db() as conn:
        rows = conn.execute("SELECT file, build, count FROM downloads WHERE device = ? "
                            "ORDER BY build DESC", (device,)).fetchall()
    return rows, sum(r["count"] for r in rows)


def _changelog_md():
    try:
        with urllib.request.urlopen("https://raw.githubusercontent.com/" + REPO +
                                    "/main/docs/changelog.md", timeout=10) as resp:
            return resp.read().decode()
    except OSError:
        return ""


def _posts(md, limit=None):
    """The changelog's "## Build N" sections as news posts."""
    posts, cur = [], None
    for line in md.splitlines():
        if line.startswith("## "):
            cur = {"title": line[3:].strip(), "items": []}
            posts.append(cur)
        elif line.startswith("- ") and cur is not None:
            cur["items"].append(line[2:].strip())
    return posts[:limit] if limit else posts


def _post_html(p, n):
    items = "".join(f"<li>{html.escape(i)}</li>" for i in p["items"])
    return (f'<article class="post" id="b{n}"><h2>CandyOS {html.escape(p["title"])}</h2>'
            f'<p class="byline">Release notes</p><ul>{items}</ul></article>')


def _label(b):
    num = re.match(r"candyos-(\d+)-", b["file"])
    return f'Build {num.group(1)}' if num else b["file"]


@app.get("/", response_class=HTMLResponse)
def home():
    posts = _posts(_changelog_md(), 5)
    entries = "".join(
        f'<li><span class="date">{html.escape(p["title"].replace("Build ", "#"))}</span>'
        f'<a href="/blog#b{i}">CandyOS {html.escape(p["title"])}</a></li>'
        for i, p in enumerate(posts)) or "<li>News is on its way.</li>"
    return page("CandyOS", (SITE / "home.html").read_text().replace("{{entries}}", entries),
                home=True)


_guide_cache = {}


def _guide_md(name):
    """A docs/ guide from the repo (cached 10 min), so the site always shows the current one."""
    at, text = _guide_cache.get(name, (0, ""))
    if time.time() - at < 600 and text:
        return text
    try:
        with urllib.request.urlopen(f"https://raw.githubusercontent.com/{REPO}/main/docs/"
                                    f"{name}", timeout=10) as resp:
            text = resp.read().decode()
        _guide_cache[name] = (time.time(), text)
    except OSError:
        pass
    return text


def _inline(s):
    """`code`, **bold** and [links](url) in one line of escaped Markdown."""
    s = html.escape(s)
    s = re.sub(r"`([^`]+)`", r"<code>\1</code>", s)
    s = re.sub(r"\*\*([^*]+)\*\*", r"<b>\1</b>", s)

    def link(m):
        text, url = m.group(1), m.group(2)
        if not re.match(r"https?://|/", url):
            url = _doc_url(url)
        return f'<a href="{url}">{text}</a>'
    s = re.sub(r"\[([^\]]+)\]\(([^)\s]+)\)", link, s)
    # <https://...> autolinks (escaped to &lt;...&gt; above) and *italics*
    s = re.sub(r"&lt;(https?://[^&\s]+)&gt;", r'<a href="\1">\1</a>', s)
    return re.sub(r"(?<![*\w])\*([^*\s][^*]*)\*(?![*\w])", r"<i>\1</i>", s)


def _doc_url(name):
    """Where a link to another docs/ guide goes: this site when it shows that guide."""
    base, _, anchor = name.partition("#")
    anchor = "#" + anchor if anchor else ""
    if base == "maintaining.md":
        return "/maintain" + anchor
    for code, d in DEVICES.items():
        if d["guide"] == base:
            return f"/guides/{code}{anchor}"
    return f"https://github.com/{REPO}/blob/main/docs/{name}"


def render_md(md):
    """The small Markdown the guides use: headings, paragraphs, lists, code blocks."""
    out, para, items, code = [], [], None, None
    list_tag = "ul"

    def flush():
        nonlocal para, items
        if para:
            out.append("<p>" + _inline(" ".join(para)) + "</p>")
            para = []
        if items is not None:
            out.append(f"<{list_tag}>" + "".join(f"<li>{_inline(i)}</li>" for i in items)
                       + f"</{list_tag}>")
            items = None

    for line in md.splitlines():
        if code is not None:
            if line.startswith("```"):
                out.append("<pre><code>" + html.escape("\n".join(code)) + "</code></pre>")
                code = None
            else:
                code.append(line)
            continue
        if line.startswith("```"):
            flush()
            code = []
        elif m := re.match(r"(#{1,3}) (.*)", line):
            flush()
            n = len(m.group(1))
            cls = ' class="thin"' if n == 1 else ""
            out.append(f"<h{n}{cls}>{_inline(m.group(2))}</h{n}>")
        elif m := re.match(r"\s*(?:[-*]|(\d+)\.) (.*)", line):
            if para:
                flush()
            tag = "ol" if m.group(1) else "ul"
            if items is None or tag != list_tag:
                flush()
                items, list_tag = [], tag
            items.append(m.group(2))
        elif line.startswith("  ") and items:
            items[-1] += " " + line.strip()
        elif not line.strip():
            flush()
        else:
            if items is not None:
                flush()
            para.append(line.strip())
    flush()
    return "\n".join(out)


@app.get("/maintain", response_class=HTMLResponse)
def maintain():
    md = _guide_md("maintaining.md")
    body = render_md(md) if md else (
        '<h1 class="thin">Want to maintain a device?</h1><p>The guide couldn\'t be loaded '
        'right now. It\'s also on <a href="https://github.com/' + REPO +
        '/blob/main/docs/maintaining.md">GitHub</a>.</p>')
    return page("Maintain a device", f'<div class="content guide">{body}</div>')


# Themes anyone may share: open licences, original builds on F-Droid's archive, source linked.
# Linking F-Droid's signed APKs (not rehosting) keeps each theme its author's release.
FDROID = "https://f-droid.org/archive/"
THEMES = [
    {"name": "Candy Stripe", "author": "CandyOS", "licence": "CC0 (public domain)",
     "builtin": True, "preview": "candy-stripe.jpg",
     "source": "https://github.com/" + REPO + "/tree/main/apps/CandyStripeTheme",
     "parts": "Style (candy pink, gold and mint for Holo's accents), notification shade, "
              "icons (CandyOS's own, in candy colours), wallpapers, lock screen, boot animation (Candy Glow)",
     "note": "CandyOS's own theme, in candyos.net's colours."},
    {"name": "Great Freedom", "author": "CyanogenMod", "licence": "Apache 2.0",
     "apk": "org.cyanogenmod.great.freedom_9.apk", "preview": "great-freedom.jpg",
     "source": "https://github.com/elelinux/GreatFreedom",
     "parts": "Style, icons, wallpapers, lock screen, fonts, sounds",
     "note": "Its Lato font is under the SIL Open Font License."},
    {"name": "Onze", "author": "xphnx", "licence": "GPL 3.0",
     "apk": "org.tw.onze.cmtheme_37.apk", "preview": "onze.jpg",
     "source": "https://gitlab.com/xphnx/onze_cm11_theme",
     "parts": "Icons, wallpapers, lock screen, sounds"},
    {"name": "ChocoUI (XDA colors)", "author": "EnricoD", "licence": "Apache 2.0",
     "apk": "com.xda.theme.cyanogenmod_4.apk", "preview": "chocoui.jpg",
     "source": "https://github.com/enricocid/ChocoUI---XDA-Colors",
     "parts": "Style, wallpapers, lock screen"},
    {"name": "JellyRevenge", "author": "EnricoD", "licence": "Apache 2.0",
     "apk": "com.jelly.theme.revenge_11.apk", "preview": "jellyrevenge.jpg",
     "source": "https://archive.softwareheritage.org/browse/origin/?origin_url="
               "https://github.com/enricocid/JellyRevenge-CM11-theme",
     "parts": "Style, wallpapers, lock screen, boot animation"},
    {"name": "Fira", "author": "mmk2410", "licence": "MIT",
     "apk": "org.mmk2410.cyngn.theme.fira_1.apk", "preview": "fira.jpg",
     "source": "https://f-droid.org/packages/org.mmk2410.cyngn.theme.fira/",
     "parts": "Font", "note": "Fira fonts are under the SIL Open Font License."},
    {"name": "DejaVu Fonts", "author": "kmac", "licence": "BSD 3-Clause",
     "apk": "kmac.dejavu_fonts_10.apk", "preview": "dejavu.jpg",
     "source": "https://f-droid.org/packages/kmac.dejavu_fonts/",
     "parts": "Font"},
]


@app.get("/themes", response_class=HTMLResponse)
def themes():
    """Free CM11 themes for the Theme Chooser's "Get more" button."""
    e = html.escape
    cards = []
    for t in THEMES:
        img = (f'<img class="theme-shot" src="/static/themes/{t["preview"]}" '
               f'alt="{e(t["name"])} preview" loading="lazy">' if t["preview"]
               else '<div class="theme-shot theme-font">Aa</div>')
        note = f'<p class="theme-note">{e(t["note"])}</p>' if t.get("note") else ""
        cards.append(
            f'<div class="theme">{img}<div class="theme-info"><h2>{e(t["name"])}</h2>'
            f'<p class="theme-by">by {e(t["author"])} &middot; {e(t["licence"])}</p>'
            f'<p>{e(t["parts"])}</p>{note}'
            + (f'<p><span class="builtin">Built into CandyOS</span> '
               if t.get("builtin") else
               f'<p><a class="btn" href="{e(t.get("url") or FDROID + t["apk"])}">Download</a> ')
            + f'<a href="{e(t["source"])}">Source</a></p></div></div>')
    body = (
        '<div class="content"><h1 class="thin">Themes</h1>'
        '<p>CandyOS runs CyanogenMod 11 themes as they are, no converting. These are free, '
        'open-licence themes: our own Candy Stripe, which comes built in, and themes from '
        'their authors downloaded from the F-Droid archive.</p>'
        '<p><b>To install:</b> tap Download, open the file, and allow your browser to '
        'install apps if asked. Then open <b>Themes</b> and pick it. You can mix parts, '
        'like one theme\'s icons with another\'s wallpaper.</p>'
        '<p class="theme-note">Previews show CandyOS Settings drawn from each theme\'s own '
        'files (Great Freedom\'s is its author\'s screenshot). Any CM11 theme APK you have '
        'works the same way. Themes '
        'made for later CyanogenMod versions partly apply.</p>'
        f'<div class="themes">{"".join(cards)}</div>'
        '<h2>Made a theme?</h2><p>If you\'ve made a CM11 theme under an open licence, '
        f'<a href="https://github.com/{REPO}/issues">open an issue</a> and we\'ll add it.</p>'
        '</div>')
    return page("Themes", body)


@app.get("/install", response_class=HTMLResponse)
def install():
    """The web installer: flashes CandyOS Recovery and sideloads CandyOS over WebUSB."""
    devices = {code: {"name": _full(d), "products": d.get("products", [code]),
                      "flash": d.get("flash", []), "preinstall": d.get("preinstall")}
               for code, d in DEVICES.items()}
    # JSON inside <script>: keep "</" from ending the tag early.
    data = json.dumps(devices).replace("</", "<\\/")
    return page("Install CandyOS", (SITE / "install.html").read_text().replace("{{devices}}", data))


@app.get("/guides", response_class=HTMLResponse)
def guides():
    items = "".join(f'<li><a href="/guides/{code}">Install CandyOS on the {html.escape(_full(d))}</a>'
                    f' <span class="sub">({code})</span></li>' for code, d in DEVICES.items())
    body = (f'<div class="content guide"><h1 class="thin">Guides</h1><h2>Installing</h2>'
            f'<ul>{items}</ul><p>Already on CandyOS? Updates arrive in Settings &gt; System '
            f'updates.</p><h2>Helping out</h2><ul><li><a href="/maintain">Want to maintain a '
            f'device?</a></li><li><a href="/report">Sending a bug report</a></li></ul></div>')
    return page("Guides", body)


@app.get("/guides/{dev}", response_class=HTMLResponse)
def guide(dev: str):
    code = next((c for c in DEVICES if c.lower() == dev.lower()), None)
    if code is None:
        raise HTTPException(status_code=404)
    d = DEVICES[code]
    md = _guide_md(d["guide"])
    top = (f'<p class="warn">Files for this phone are on the <a href="/get/{code}">downloads '
           f'page</a>. Installing for the first time wipes the phone, so back up first. '
           f'Prefer clicking to typing commands? Use the <a href="/install?phone={code}">web '
           f'installer</a>.</p>')
    body = render_md(md) if md else (
        f'<h1 class="thin">Installing on the {html.escape(_full(d))}</h1><p>The guide '
        f'couldn\'t be loaded right now. It\'s also on <a href="https://github.com/{REPO}/'
        f'blob/main/docs/{d["guide"]}">GitHub</a>.</p>')
    return page(f"Install on the {_full(d)}", f'<div class="content guide">{top}{body}</div>')


@app.get("/blog", response_class=HTMLResponse)
def blog():
    posts = "".join(_post_html(p, i) for i, p in enumerate(_posts(_changelog_md())))
    return page("Blog", '<div class="content"><h1 class="thin">From the blog</h1>' +
                (posts or "<p>The blog couldn't be loaded right now.</p>") + "</div>")


@app.get("/changelog")
def changelog():
    return HTMLResponse(status_code=301, headers={"Location": "/blog"})


def _full(d):
    """ "Google Pixel 6a", but "OnePlus 12R" / "Fairphone 4" (the name already says it)."""
    return d["name"] if d["name"].startswith(d["maker"]) else f'{d["maker"]} {d["name"]}'


def _asset(b, name):
    return b["url"].rsplit("/", 1)[0] + "/" + name


@app.get("/get", response_class=HTMLResponse)
@app.get("/get/{dev}", response_class=HTMLResponse)
def downloads(dev: str = "", type: str = ""):
    if dev and dev not in DEVICES:
        raise HTTPException(404)
    branch = type if type in ("stable", "nightly") else ""
    q = f"?type={branch}" if branch else ""
    here = "/get" + ("/" + dev if dev else "")
    types = "".join(f'<li><a class="{"on" if branch == v else ""}" href="{here}{"?type=" + v if v else ""}">'
                    f'{v or "all"}</a></li>' for v in ("", "stable", "nightly"))
    side = [f'<li><a class="{"on" if not dev else ""}" href="/get{q}">all</a></li>']
    for maker in sorted({d["maker"] for d in DEVICES.values()}):
        side.append(f'<li class="maker">{maker}</li>')
        for code, d in DEVICES.items():
            if d["maker"] == maker:
                side.append(f'<li><a class="{"on" if code == dev else ""}" '
                            f'href="/get/{code}{q}">{d["name"]}</a></li>')
    rows = []
    for code, d in DEVICES.items():
        if dev and code != dev:
            continue
        # Stable first, like get.cm; a promoted stable is the same zip as its nightly,
        # so the nightly row is left out when it's that very build.
        builds = [(br, feed(code, br)) for br in ("stable", "nightly") if branch in ("", br)]
        builds = [(br, b) for br, b in builds if b]
        if len(builds) == 2 and builds[0][1]["file"] == builds[1][1]["file"]:
            builds = builds[:1]
        if not builds:
            none = f"No {branch} build yet" if branch == "stable" else "No build yet - coming soon"
            rows.append(f'<tr><td><b>{code}</b><br><span class="sub">{_full(d)}</span><br><span class="maint">Maintainer: {html.escape(d.get("maintainer", ""))}'
                        f'</span></td><td colspan="5" class="sub">{none}</td></tr>')
            continue
        for br, b in builds:
            rows.append(_build_row(code, d, br, b))
    body = f'''<div class="portal">
<aside class="filters">
  <h4>Type</h4><ul>{types}</ul>
  <h4>Devices</h4><ul>{"".join(side)}</ul>
  <p class="maintain-cta">Don't see your phone?<br><a href="/maintain">Maintain a device</a></p>
</aside>
<section class="builds">
  <p class="warn"><b>Installing for the first time wipes the phone.</b> Back up first and
  follow the install guide, or use the <a href="/install">web installer</a>. Already on CandyOS? Updates arrive in Settings &gt; System updates.</p>
  <p class="sub"><b>Stable</b> builds are nightlies that have been tested on the phone. <b>Nightly</b>
  builds come out overnight whenever something changed: newest features, less tested.
  Pick which you get in System updates &gt; Update branch.</p>
  <table class="grid"><tr><th>Device</th><th>Type</th><th>CandyOS Build</th>
  <th>CandyOS Recovery</th><th>Downloads</th><th>Date Added</th></tr>{"".join(rows)}</table>
</section></div>'''
    return page("Downloads", body, portal=True)


def _build_row(code, d, br, b):
    rec = d["recovery"]
    stats, total = download_stats(code)
    mine = next((r["count"] for r in stats if r["file"] == b["file"]), 0)
    older = "".join(f'<li>Build {r["build"]}: {r["count"]:,}</li>' for r in stats)
    dl = (f'<span class="dl"><b>{mine:,}</b> downloads</span>'
          f'<details class="dlall"><summary>{total:,} across all builds</summary>'
          f'<ul>{older}</ul></details>' if stats else '<span class="dl sub">no downloads yet</span>')
    # UTC from the server; the page script shows it in the visitor's own time zone.
    when = (f'<time class="local" data-ts="{int(b["date"])}">'
            f'{time.strftime("%Y-%m-%d<br>%H:%M", time.gmtime(b["date"]))} UTC</time>')
    sha = (f'<span class="sha">sha256: {html.escape(b["sha256"])}</span>'
           if b.get("sha256") else "")
    guide = f"/guides/{code}"
    return (
        f'<tr><td><b>{code}</b><br><span class="sub">{_full(d)}</span><br><span class="maint">Maintainer: {html.escape(d.get("maintainer", ""))}</span></td>'
        f'<td><span class="btype {br}">{br}</span></td>'
        f'<td><a href="{html.escape(b["url"])}"><b>Download:</b> {html.escape(b["file"])}</a>'
        f' ({b["size"] / 1e6:.1f} MB)<br>{sha}</td>'
        f'<td><a href="{html.escape(_asset(b, rec))}"><b>Download:</b> {rec}</a><br>'
        f'<a class="sub" href="{guide}">install guide</a></td>'
        f'<td>{dl}</td><td class="sub">{when}</td></tr>')


@app.get("/report", response_class=HTMLResponse)
def report_help():
    return page("Report a bug", '<div class="content">' + (SITE / "report.html").read_text() +
                "</div>")
