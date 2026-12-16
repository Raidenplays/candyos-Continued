#!/usr/bin/env bash
# CandyOS server setup: turn a fresh Ubuntu 24.04 server into a build machine
# that GitHub Actions drives (.github/workflows/build.yml).
#
# Usage (as root, on the server):
#   candyos-server-setup.sh https://github.com/<you>/candyos <runner-token>
#
# Get the token from the repo on GitHub: Settings > Actions > Runners >
# New self-hosted runner. It is the value after "--token" and lasts an hour.
#
# Use a throwaway server: anything the workflow runs has full control of it.

set -euo pipefail

die() { echo "candyos: ERROR: $*" >&2; exit 1; }

[ "$#" -eq 2 ] || die "usage: $0 <github-repo-url> <runner-token>"
[ "$(id -u)" -eq 0 ] || die "run this as root"
[ "$(uname -m)" = x86_64 ] || die "Android builds need an x86_64 server"
repo_url="$1"
token="$2"
runner_dir=/opt/candyos-runner

free_gb=$(df -BG --output=avail / | tail -1 | tr -dc 0-9)
[ "$free_gb" -ge 280 ] || die "only ${free_gb} GB free on /, at least 280 GB is needed"

echo "candyos: installing build packages"
export DEBIAN_FRONTEND=noninteractive
apt-get update -q
apt-get install -yq bc bison build-essential ccache curl flex g++-multilib \
    gcc-multilib git git-lfs gnupg gperf imagemagick lib32readline-dev \
    lib32z1-dev libelf-dev libncurses-dev libsdl1.2-dev libssl-dev libxml2 \
    libxml2-utils lz4 lzop openssl pngcrush protobuf-compiler python3 \
    python3-pil python3-protobuf rsync schedtool squashfs-tools unzip \
    xsltproc zip zlib1g-dev
git lfs install --system
curl -fsSL https://storage.googleapis.com/git-repo-downloads/repo -o /usr/local/bin/repo
chmod 755 /usr/local/bin/repo

# Memory peaks while the build graph is generated. Swap absorbs that.
if [ ! -e /swapfile ]; then
    echo "candyos: adding 32 GB of swap"
    fallocate -l 32G /swapfile
    chmod 600 /swapfile
    mkswap /swapfile >/dev/null
    swapon /swapfile
    echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

echo "candyos: connecting this server to $repo_url"
mkdir -p "$runner_dir"
cd "$runner_dir"
if [ ! -e config.sh ]; then
    tag=$(curl -fsSLI -o /dev/null -w '%{url_effective}' \
        https://github.com/actions/runner/releases/latest)
    version="${tag##*/v}"
    curl -fsSL "https://github.com/actions/runner/releases/download/v$version/actions-runner-linux-x64-$version.tar.gz" | tar xz
fi
./bin/installdependencies.sh >/dev/null
export RUNNER_ALLOW_RUNASROOT=1
./config.sh --unattended --replace --url "$repo_url" --token "$token" \
    --name candyos-builder --labels candyos
./svc.sh install root
./svc.sh start

echo "candyos: ready. On GitHub: Actions > Build CandyOS > Run workflow."
