# Building from GitHub

A full Android build does not fit on GitHub's own runners. It needs about
280 GB of free disk and 32 GB of RAM or more. `.github/workflows/build.yml`
runs on a rented server instead, which you start and read from the Actions tab.

1. **Enable Actions.** On a fork, open the Actions tab and enable workflows.
2. **Rent a server.** Ubuntu 24.04, x86_64, 16 cores, 64 GB RAM, 300+ GB disk.
   32 GB of RAM should work, more slowly.
3. **Get a runner token.** Repo Settings > Actions > Runners > New self-hosted
   runner. Copy the value after `--token`. It lasts an hour.
4. **Set up the server**, as root:
   ```
   curl -fsSLO https://raw.githubusercontent.com/Raidenplays/candyos-Continued/main/scripts/candyos-server-setup.sh
   bash candyos-server-setup.sh https://github.com/Raidenplays/candyos-Continued <token>
   ```
5. **Build.** Actions > Build CandyOS > Run workflow.

A failed run lists its errors on the run page and attaches the full log. A
passing run attaches the emulator zip for Android Studio. The source tree stays
on the server, so later runs are much faster than the first.

## Keep it safe and cheap

* Delete the server when you are done. Most hosts bill a stopped server too.
* Use a throwaway server with nothing else on it. This repo is public, and a
  workflow run controls the whole machine. Set Settings > Actions > General >
  "Require approval for all external contributors", and do not approve runs
  from people you do not know while the server is connected.
