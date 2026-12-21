#!/data/data/com.termux/files/usr/bin/bash
set -e

REPO_URL="${1:-https://github.com/ZulhanPedia/TVQuu.git}"
TAG_VER="${2:-v3.4.0}"

echo "=== Push TVQuu v3.4.0 (Background Play ala Brave + PiP + Popup Update Baru) ==="
pkg update -y && pkg install -y git unzip

git init
git branch -M main
git add .
git commit -m "TVQuu v3.4.0: Brave-style background playback, foreground service, custom update dialog" || true
git remote remove origin 2>/dev/null || true
git remote add origin "$REPO_URL"
git push -u origin main --force
git tag -f "$TAG_VER"
git push origin "$TAG_VER" --force

echo ""
echo "Berhasil! Buka https://github.com/ZulhanPedia/TVQuu/actions & /releases untuk mengunduh APK."
