# CandyOS web installer

The source of candyos.net/install. It flashes CandyOS Recovery over fastboot
([fastboot.js](https://github.com/kdrag0n/fastboot.js)) and sideloads the CandyOS zip over
ADB ([WebADB](https://github.com/yume-chan/ya-webadb)), from the browser with WebUSB. People
choose files they downloaded; the page downloads nothing itself.

Each phone's steps (which images go to which partitions, any first-install step) come from
`DEVICES` in `../server/app.py`, so adding a phone there adds it to the installer.

Rebuild after changing `src/installer.js`:

```
npm ci
npm run build
```

That writes `../server/site/static/install/installer.js`, which is committed so the site
needs no build step. Licences of the bundled libraries are in
`../server/site/static/install/THIRD_PARTY.txt`.
