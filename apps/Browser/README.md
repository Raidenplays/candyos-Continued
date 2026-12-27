# Browser (CyanogenMod 11)

CyanogenMod 11's Browser, `com.android.browser`, from CyanogenMod/LineageOS
`android_packages_apps_Browser` at `cm-11.0` (`4aea0ec1`): the Android 4.4 Browser (tabs
with the card-stack tab switcher, the quick-controls pie, bookmarks with thumbnails,
history, saved pages, incognito tabs, the bookmark widget and its settings) with CM's
additions: more search engines, a user-agent choice, full-screen mode, a cookie whitelist
("cookie muncher") and a most-visited home page.

It replaces LineageOS's Jelly: `candyos-sync.sh` copies this directory to
`packages/apps/Jelly` and the module takes Jelly's name so the product package list
picks it up. The package stays 4.4's `com.android.browser`. It also overrides the
platform's `BookmarkProvider` stub, which claims the same provider authorities.
`vendor/candyos` makes it the default browser (`config_defaultBrowser`).

It was first ported from AOSP `android-4.4.4_r1` (commits `cc4bd931`, `e239d228`); that
port's Android 10-17 work was replayed onto CM11's source. The first commit under this
directory is the untouched CM11 source, plus the hidden
platform classes and android-common files 4.4 built it against (see
`third_party/SOURCES`). `git log -p -- apps/Browser` shows every change made to them. The
look is the donor's.

## Try it without building the ROM

```
cd apps/Browser/standalone
gradle :assembleRelease
```

This needs the Android SDK (platform 29). The APK lands in
`standalone/build/outputs/apk/release/`, signed with the local debug key.

* Needs Android 10 or newer.
* It installs beside any other browser. Every phone has the platform's bookmark provider
  stub on 4.4's provider authorities, so this build's bookmarks provider uses its own
  (`com.android.browser.candyos`; see `BrowserAuthority` and `standalone/overlay/`). The
  ROM build uses 4.4's.

## What changed from the donor, and why

| Area | Change |
|---|---|
| Hidden platform classes | 4.4's `BrowserContract`, `Browser` (the bookmarks and history API) and `WebAddress` are hidden now and moved into the app as `com.android.browser.platformsupport`. The platform still carries hidden copies under the old names, which would shadow them. The same goes for the hidden `SeekBarPreference`, the internal `YesNoPreference`, the SSL certificate view and its layout, and the incognito start page, all 4.4's own code and resources. |
| WebView | 4.4's Chromium WebView already answered the old WebKit hooks this way, and `WebViewCompat` keeps those answers: no embedded title bar, page width from the scroll range, touch icon URL from `onReceivedTouchIconUrl()`. The JavaScript-interface and private-browsing constructors are gone; interfaces are added afterwards. Downloads use the public `DownloadListener` (the referrer is the tab's page). File uploads come through `onShowFileChooser()`, translated into 4.4's upload code. History clearing uses `doUpdateVisitedHistory()`. Removed debug switches (`setNavDump`, `debugDump`, platform notifications) are dropped. |
| Renderer crashes | The WebView's renderer is its own process now. If it dies, the tab gets a fresh WebView and reloads; without this the whole Browser was killed. |
| Removed features | The HTML5 application cache (gone from WebView in Android 13) and Android Beam (gone in 14) are used only where the platform still has them, called by name. |
| Plain http:// | Allowed (`usesCleartextTraffic`); apps block it by default from Android 9. |
| History and Saved pages | 4.4.4 left only the Bookmarks tab on the bookmarks screen, though its menu still opens that screen for History and Saved pages, which then showed bookmarks. The History and Saved pages tabs are back, as in 4.2; the pages are 4.4's. |
| Incognito tabs | The old WebKit WebView answered `browser:incognito` with the framework's start page. That page (all of 4.4's languages) is now in the app. Incognito tabs keep no history, as in 4.4. As with 4.4's own Chromium WebView, cookies are shared with normal tabs: the WebView has no per-tab private mode, so the start page's line about cookies does not hold. |
| Apache HTTP | Touch icons, MIME type checks, search suggestions and account login keep 4.4's `AndroidHttpClient` through the platform's `org.apache.http.legacy` library. The proxy comes from the system proxy selector (`ProxyCompat`). |
| Search | The system web-search app is found through the package manager, and its suggestions are queried the way 4.4's hidden `SearchManager.getSuggestions()` did. Without one, the built-in search engines are used, as before. |
| Private framework resources | `@*android:` references resolve to the wrong resource on later platforms, so the drawables and the "Find on page" string are copied from 4.4's framework as `fw_*`. |
| CM11 incognito tabs | CM11 turns caching, storage, geolocation and form data off for an incognito WebView; the AppCache setters it also called are gone since Android 13 and dropped. |
| CM11 cookie whitelist | Clearing every cookie but the whitelisted ones works as before. The WebView can no longer count its cookies (`countCookies()` was hidden), so the toast says the other cookies were deleted and how many whitelisted ones were kept. |
| Other | Notification channel for the storage warning; `getContext()` and padding getters for hidden `View` fields; public replacements for `MenuBuilder`, `StrictMode` spans, internal styleables, `Base64`, `FileUtils`, `/proc/stat` reading and the bookmarks context menu's item info. AndroidX for the support library. `EventLogTags` written out (it was generated). |

Removed: the old makefiles, ProGuard file and the instrumentation tests, which need the
platform's internal test APIs.

## Tested

CM11 port, on Raiden's phone (test APK), 2026-12-27: pages load (Google's home page).

CM11 port, on the Android 17 emulator, 2026-12-27: the Browser starts and stays up, the
title bar, the menu with CM11's Fullscreen and Request desktop site, and CM11's
settings (General, Privacy & security, Accessibility, Advanced, Bandwidth management,
Labs) open. The system WebView's renderer crashes in this emulator (inside
`libwebviewchromium.so`; any app hits it), so pages could not be shown there; the
Browser's renderer-crash handling keeps it running.

The 4.4.4 port before it, on the Android 11 emulator, 2026-12-26: opening pages over
https and http, from the app and from a link, the certificate warning and certificate
view, the tab switcher and a new tab, the menu, bookmarks, the restored History and Saved
pages tabs, history entries, address-bar suggestions from bookmarks, saving a bookmark,
settings, and an incognito tab (start page, kept out of history).

Not tested: CM11's cookie whitelist
and most-visited home page, downloads, uploads, the bookmark widget, saved pages, search
suggestions from the network, sync accounts, tablets, and the ROM (Soong) build.
