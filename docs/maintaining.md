# Want to maintain a device?

CandyOS grows one phone at a time, and each phone needs someone who owns it and
looks after it. If you'd like CandyOS on your phone, you can become its maintainer.

Here's how it works: you look after your phone's files, and CandyOS's build
server does the building. Every official build is made and signed by the CandyOS
server, so updates arrive in the Updater the same way on every phone, and your
name goes on the Maintainer line on the downloads page.

## What you need

- **The phone itself.** You'll test every build on it before it goes out, so you
  need to be able to flash it and recover it if something goes wrong.
- **An unlocked bootloader.** Check that your phone can be unlocked (some carrier
  models can't).
- **LineageOS 24.0 support.** CandyOS is built on LineageOS 24.0 (Android 17). The
  easiest phones to add are ones LineageOS supports officially. Look for yours at
  [wiki.lineageos.org/devices](https://wiki.lineageos.org/devices). A phone with a
  good, working unofficial 24.0 device tree can work too, but expect more fixing.
- **A GitHub account,** for sending your changes as pull requests.
- **Time to keep it going.** Maintaining means testing new builds and fixing
  problems that only happen on your phone, not just getting the first build out.

You don't need a computer that can build Android (the CandyOS server does that),
but it helps a lot if you have one: about 300 GB free and 32 GB of RAM. See
[Getting started](getting-started.md) for building on your own machine.

## Step 1: Say hello first

Before doing the work, tell us which phone you want to maintain: open an issue on
[GitHub](https://github.com/Raidenplays/candyos-Continued/issues) with the phone's
name, its LineageOS codename (like `rav` for the moto g8) and whether LineageOS
supports it officially. That way nobody else starts on the same phone, and we can
warn you early about anything tricky.

## Step 2: Find your phone's trees

Every phone needs three kinds of source code, which LineageOS already publishes for
supported phones:

- **Device tree,** like `LineageOS/android_device_motorola_rav`: how to build for
  the phone. Many phones also have a **common tree** shared with sister models
  (`android_device_motorola_sm6125-common`).
- **Kernel,** like `LineageOS/android_kernel_motorola_sm6125`.
- **Vendor blobs,** the phone maker's closed drivers, from
  [TheMuppets](https://github.com/TheMuppets) (`proprietary_vendor_motorola_rav`).

The device tree's `lineage.dependencies` file lists the other repositories it
needs. Follow it (and the dependencies of those) until you have the full list. Use
the `lineage-24.0` branch of each.

## Step 3: Fork and branch

1. Fork [Raidenplays/candyos-Continued](https://github.com/Raidenplays/candyos-Continued).
2. Create a branch from `fp4-test` (the branch official builds come from), named
   after your phone, like `device-rav`.

## Step 4: Add your phone

Your pull request touches a few files. Use the moto g8 (`rav`) as the example to
copy: every one of these already has a `rav` entry.

1. **`manifest/<codename>.xml`** (codename in lowercase). List every repository
   from Step 2 with `revision="lineage-24.0"` and `clone-depth="1"`. Copy
   `manifest/rav.xml` and change the paths and names.
2. **`scripts/candyos-server-build.sh`**: add your codename to the list of targets
   (the `case "$target" in` line and the error message under it).
3. **`.github/workflows/build.yml`**: add your codename to the `target` options,
   so the build can be started for your phone.
4. **`docs/install-<codename>.md`**: install instructions for your phone. Start
   from LineageOS's install guide for it and use CandyOS's files instead. Keep
   every safety step, especially anything about firmware versions or copying
   partitions to the other slot, because skipping those can brick a phone. Copy
   `docs/install-rav.md` for the layout.
5. **`website/server/app.py`**: add your phone to `DEVICES` at the top: its
   codename, name, maker, install guide, which image is its recovery, and your
   name as maintainer.
6. **Phone-only settings (optional):** if your phone needs a setting only it
   uses, put it in `vendor/candyos/overlay-<codename>/`, which is only added to
   your phone's build. `vendor/candyos/overlay-rav/` hides the moto g8's second
   camera, for example.

Don't change shared CandyOS code for your phone alone. If your phone needs a
change that affects every phone, explain it in the pull request so it can be
checked on the others.

## Step 5: Test it (if you can build)

If you have a build machine, set up the tree with
[Getting started](getting-started.md), then build your phone:

```
scripts/candyos-server-build.sh ~/android/lineage ~/candyos-results <codename>
```

Your local build is signed with test keys, so it can't receive official updates.
That's fine for testing. Once it's official, flash the official build.

If you can't build, skip this step. The first official build will be your test.

## Step 6: Open the pull request

Open a pull request from your branch into `fp4-test`. Say:

- which phone it is, and that you own it
- whether you built and booted it yourself, and what you tested
- anything that doesn't work yet

Once it's reviewed and merged, the CandyOS server builds your phone. You flash that
build and report back. When it works, it's published: it appears on candyos.net
under Download with your name as maintainer, and the Updater on your phone starts
receiving official updates.

## Keeping it going

As a maintainer you:

- **Test each new build** for your phone and report problems before others hit them.
- **Fix phone-only bugs** with pull requests, the same way as Step 4.
- **Look into bug reports for your phone.** People send them with the CandyOS Bug
  Reporter app, and reports for your phone are passed on to you.
- **Keep your trees current** when LineageOS moves things around.

If you need to step away, just say so. It's better to hand a phone over than
leave it without updates.

## Building your own way

Prefer to run your own builds? You can always build CandyOS for any phone
yourself. Those builds are signed with your own keys, so they're personal or
community builds, not official ones, and they don't get official updates.
