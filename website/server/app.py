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
    "FP4": {"name": "Fairphone 4", "maker": "Fairphone", "guide": "install-webusb.md"},
    "bluejay": {"name": "Pixel 6a", "maker": "Google", "guide": "install-bluejay.md"},
    "rav": {"name": "moto g8", "maker": "Motorola", "guide": "install-rav.md"},
    "aston": {"name": "OnePlus 12R", "maker": "OnePlus", "guide": "install-aston.md"},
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


def page(title: str, body: str) -> HTMLResponse:
    tpl = (SITE / "page.html").read_text()
    return HTMLResponse(tpl.replace("{{title}}", html.escape(title)).replace("{{body}}", body))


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
        f'<span class="when">{time.strftime("%b %d %H:%M", time.localtime(x["received"]))}'
        f' · {html.escape(x["build"] or "")}</span></a>' for x in rows)
    return page("Bug reports", f'<h1>Bug reports</h1><p>{tabs}</p>'
                               f'{items or "<p>Nothing here.</p>"}')


@app.get("/admin/report/{rid}", dependencies=[Depends(admin)])
def show(rid: int):
    with db() as conn:
        x = conn.execute("SELECT * FROM reports WHERE id = ?", (rid,)).fetchone()
    if not x:
        raise HTTPException(404)
    e = lambda v: html.escape(v or "")
    info = json.loads(x["info"] or "{}")
    facts = "".join(f"<tr><th>{e(k)}</th><td>{e(str(v))}</td></tr>" for k, v in
                    [("Phone", f'{x["model"]} ({x["device"]})'), ("Build", x["build"]),
                     ("Android", x["android"]), ("Security patch", x["patch"]),
                     ("Contact", x["contact"])] + sorted(info.items()))
    shot = (f'<p><img class="shot" src="/admin/report/{rid}/screenshot"></p>'
            if x["screenshot"] else "")
    buttons = "".join(f'<form method="post" action="/admin/report/{rid}/status/{s}">'
                      f'<button>Mark {s}</button></form>' for s in ("seen", "fixed", "closed"))
    return page(f"Report #{rid}", f'''<p><a href="/admin">&larr; Inbox</a></p>
<h1>#{rid} {e(x["title"])}</h1><p class="when">status: {e(x["status"])}</p>
<div class="actions">{buttons}</div>
<h2>What happened</h2><pre class="text">{e(x["description"])}</pre>
<h2>Steps</h2><pre class="text">{e(x["steps"])}</pre>
<h2>Phone</h2><table>{facts}</table>{shot}
<h2>Logs</h2><pre class="logs">{e(x["logs"])}</pre>''')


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


def feed(device: str):
    """The newest build a phone would be offered, from ota/<device>.json (cached 10 min)."""
    cached = _feeds.get(device)
    if cached and time.time() - cached[0] < 600:
        return cached[1]
    build = None
    try:
        with urllib.request.urlopen(FEED_URL.format(device=device), timeout=10) as resp:
            entries = json.load(resp)
        if entries:
            e = max(entries, key=lambda x: x.get("datetime", 0))
            f = e["files"][0]
            build = {"file": f["filename"], "url": f["url"],
                     "size": f["size"], "date": e.get("datetime", 0)}
    except (OSError, ValueError, KeyError, IndexError):
        pass
    _feeds[device] = (time.time(), build)
    return build


def _changelog_md():
    try:
        with urllib.request.urlopen("https://raw.githubusercontent.com/" + REPO +
                                    "/fp4-test/docs/changelog.md", timeout=10) as resp:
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


def _post_html(p):
    items = "".join(f"<li>{html.escape(i)}</li>" for i in p["items"])
    return (f'<article class="post"><h2>CandyOS {html.escape(p["title"])}</h2>'
            f'<p class="byline">Release notes</p><ul>{items}</ul></article>')


def _label(b):
    num = re.match(r"candyos-(\d+)-", b["file"])
    return f'Build {num.group(1)}' if num else b["file"]


@app.get("/", response_class=HTMLResponse)
def home():
    side = []
    for dev, d in DEVICES.items():
        b = feed(dev)
        state = (f'<span class="ok">{_label(b)}</span>' if b
                 else '<span class="soon">coming soon</span>')
        side.append(f'<li><a href="/get/{dev}">{d["maker"]} {d["name"]}</a> {state}</li>')
    posts = "".join(_post_html(p) for p in _posts(_changelog_md(), 3)) or \
        '<article class="post"><p>News is on its way.</p></article>'
    body = (SITE / "home.html").read_text().replace("{{devices}}", "".join(side)) \
        .replace("{{posts}}", posts)
    return page("CandyOS", body)


@app.get("/get", response_class=HTMLResponse)
def downloads():
    rows = []
    for maker in sorted({d["maker"] for d in DEVICES.values()}):
        rows.append(f'<tr class="maker"><td colspan="3">{maker}</td></tr>')
        for dev, d in DEVICES.items():
            if d["maker"] != maker:
                continue
            b = feed(dev)
            latest = (f'{_label(b)} &middot; {time.strftime("%Y-%m-%d", time.gmtime(b["date"]))}'
                      if b else "coming soon")
            rows.append(f'<tr><td><a href="/get/{dev}">{d["name"]}</a></td>'
                        f'<td class="code">{dev}</td><td>{latest}</td></tr>')
    return page("Downloads", '<h1>Downloads</h1><p class="lead">Pick your phone. '
                '<b>Installing for the first time wipes the phone</b>, so back up first and '
                'follow its install guide. Already on CandyOS? Updates arrive in Settings &gt; '
                'System updates.</p><table class="grid"><tr><th>Device</th><th>Codename</th>'
                f'<th>Latest</th></tr>{"".join(rows)}</table>')


@app.get("/get/{dev}", response_class=HTMLResponse)
def device(dev: str):
    d = DEVICES.get(dev)
    if not d:
        raise HTTPException(404)
    b = feed(dev)
    guide = f'https://github.com/{REPO}/blob/fp4-test/docs/{d["guide"]}'
    if b:
        when = time.strftime("%Y-%m-%d", time.gmtime(b["date"]))
        table = (f'<table class="grid"><tr><th>Type</th><th>File</th><th>Size</th>'
                 f'<th>Date</th></tr><tr><td><span class="ok">official</span></td>'
                 f'<td><a href="{html.escape(b["url"])}">{html.escape(b["file"])}</a></td>'
                 f'<td>{b["size"] / 1e6:.0f} MB</td><td>{when}</td></tr></table>'
                 f'<p class="meta">Install images (recovery, boot, dtbo) are on the '
                 f'<a href="https://github.com/{REPO}/releases">release page</a>.</p>')
    else:
        table = '<p>No build has been published for this phone yet. Check back soon.</p>'
    return page(f'{d["maker"]} {d["name"]}',
                f'<p class="crumb"><a href="/get">Downloads</a> &rsaquo; {d["maker"]}</p>'
                f'<h1>{d["maker"]} {d["name"]} <span class="code">({dev})</span></h1>'
                f'{table}<h2>Installing</h2><p>Follow the <a href="{guide}">install guide '
                f'for the {d["name"]}</a>. Do not continue after something fails.</p>')


@app.get("/changelog", response_class=HTMLResponse)
def changelog():
    posts = "".join(_post_html(p) for p in _posts(_changelog_md()))
    return page("Changelog", "<h1>Changelog</h1>" +
                (posts or "<p>The changelog couldn't be loaded right now.</p>"))


@app.get("/report", response_class=HTMLResponse)
def report_help():
    return page("Report a bug", (SITE / "report.html").read_text())
