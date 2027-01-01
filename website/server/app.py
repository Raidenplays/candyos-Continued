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
    "FP4": {"name": "Fairphone 4", "guide": "install-webusb.md"},
    "rav": {"name": "Motorola moto g8", "guide": "install-rav.md"},
    "bluejay": {"name": "Google Pixel 6a", "guide": "install-bluejay.md"},
    "aston": {"name": "OnePlus 12R", "guide": "install-aston.md"},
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


@app.get("/", response_class=HTMLResponse)
def home():
    cards = []
    for dev, d in DEVICES.items():
        b = feed(dev)
        if b:
            when = time.strftime("%B %d, %Y", time.gmtime(b["date"]))
            num = re.match(r"candyos-(\d+)-", b["file"])
            label = f'Build {num.group(1)}' if num else b["file"]
            dl = (f'<a class="button" href="{html.escape(b["url"])}">Download {label}</a>'
                  f'<span class="meta">{when} · {b["size"] / 1e9:.2f} GB</span>')
        else:
            dl = '<span class="meta">No build published yet.</span>'
        guide = f'https://github.com/{REPO}/blob/fp4-test/docs/{d["guide"]}'
        cards.append(f'<div class="card"><h2>{d["name"]}</h2><p class="code">{dev}</p>'
                     f'{dl}<p><a href="{guide}">Install guide</a></p></div>')
    return page("CandyOS", (SITE / "home.html").read_text().replace("{{devices}}",
                                                                    "".join(cards)))


@app.get("/changelog", response_class=HTMLResponse)
def changelog():
    try:
        with urllib.request.urlopen("https://raw.githubusercontent.com/" + REPO +
                                    "/fp4-test/docs/changelog.md", timeout=10) as resp:
            md = resp.read().decode()
    except OSError:
        md = "The changelog couldn't be loaded right now."
    out = []
    for line in md.splitlines():
        if line.startswith("## "):
            out.append(f"<h2>{html.escape(line[3:])}</h2>")
        elif line.startswith("- "):
            out.append(f"<li>{html.escape(line[2:])}</li>")
        elif line.startswith("# "):
            continue
        elif line.strip():
            out.append(f"<p>{html.escape(line)}</p>")
    return page("Changelog", "<h1>Changelog</h1>" + "\n".join(out))


@app.get("/report", response_class=HTMLResponse)
def report_help():
    return page("Report a bug", (SITE / "report.html").read_text())
