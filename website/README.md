# CandyOS website

The CandyOS site and the bug-report inbox, in one small Docker container
(`server/`): FastAPI, SQLite, no other services.

- `/` - what CandyOS is, and downloads for each phone (Fairphone 4, moto g8, Pixel 6a, OnePlus 12R). The newest build is read
  live from the OTA feeds (`ota/<device>.json`), so it's always the build phones
  are offered.
- `/changelog` - `docs/changelog.md`.
- `/report` - how to report a bug.
- `/api/report` - where the Bug Reporter app (`apps/CandyBugReport`) sends reports.
  There are size limits and a per-address limit of 6 reports an hour. Logs are scrubbed of tokens,
  passwords, emails and phone numbers on the phone and again here.
- `/admin` - the report inbox (any user name, password from `CANDYOS_ADMIN_PASSWORD`).
  Mark reports seen, fixed or closed.

## Running it on the homelab

```
cd website/server
echo "CANDYOS_ADMIN_PASSWORD=<a long password>" > .env
docker compose up -d --build
```

It listens on 127.0.0.1:8095 (the homelab only). Point the domain at it through the
Cloudflare tunnel (candyos.net -> http://localhost:8095), with HTTPS (the phone app only sends over HTTPS). Reports are stored in
`website/server/data/reports.db`; back that folder up.

## Changing the domain

The site itself doesn't care about its domain. The phone app's address is one
line: `report_url` in `apps/CandyBugReport/res/values/strings.xml`.
