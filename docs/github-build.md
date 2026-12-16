# Building from GitHub

A full Android build does not fit on GitHub's own runners. It needs about
280 GB of free disk and 32 GB of RAM or more. `.github/workflows/build.yml`
runs on a rented server instead, which you start and read from the Actions tab.

The workflow builds the **Fairphone 4 (FP4)** package by default:
`scripts/candyos-server-build.sh` installs `manifest/fp4.xml` (LineageOS
device + kernel trees, proprietary blobs from TheMuppets) before syncing,
then runs `breakfast FP4` and builds the flashable zip. No blobs need to
be extracted from a phone. For the old emulator image instead, run the
script by hand on the server with `emulator` as the third argument.

1. **Enable Actions.** On a fork, open the Actions tab and enable workflows.
2. **Rent a server.** Ubuntu 24.04, x86_64, 16 cores, 64 GB RAM, 300+ GB disk.
   32 GB of RAM should work, more slowly. Hourly-billed cloud you delete
   afterwards is cheapest for a one-off build (e.g. Hetzner CCX43:
   16 vCPU / 64 GB / 360 GB, billed per started hour, no setup fee).
3. **Get a runner token.** Repo Settings > Actions > Runners > New self-hosted
   runner. Copy the value after `--token`. It lasts an hour.
4. **Set up the server**, as root:
   ```
   curl -fsSLO https://raw.githubusercontent.com/Raidenplays/candyos-Continued/main/scripts/candyos-server-setup.sh
   bash candyos-server-setup.sh https://github.com/Raidenplays/candyos-Continued <token>
   ```
5. **Build.** Actions > Build CandyOS > Run workflow.

A failed run lists its errors on the run page and attaches the full log. A
passing run attaches the FP4 flashable zip. The boot/recovery images and
`sha256sums.txt` land next to it in the runner's `results/` directory, and
everything also stays in `/srv/candyos/lineage/out/target/product/FP4/` on
the server. If the artifact upload is refused (Actions storage quota), copy
the zip and images straight off the server **before deleting it**. The
source tree stays on the server, so later runs are much faster than the
first.

## Keep it safe and cheap

* Delete the server when you are done. Most hosts bill a stopped server too.
* Use a throwaway server with nothing else on it. This repo is public, and a
  workflow run controls the whole machine. Set Settings > Actions > General >
  "Require approval for all external contributors", and do not approve runs
  from people you do not know while the server is connected.
