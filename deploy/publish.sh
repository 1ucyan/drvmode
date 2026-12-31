#!/bin/bash
# Puts the built OneTap-v<version>.apk where installed copies update themselves from: vnlab.ru/drvmode, the only
# place versions before 3.0 know, and the open folder on Yandex Disk, the reserve:
#   deploy/publish.sh
# The disk needs an OAuth token with the right cloud_api:disk.app_folder in ~/.config/drvmode/yadisk_token.
# Where to put it is not in the repository: VNLAB_HOST (user@server), VNLAB_KEY (file of the ssh key) and VNLAB_DIR
# (folder the site hands out) come from the environment or from ~/.config/drvmode/deploy.env.
# latest.json is made from the APK itself and from its section of CHANGELOG.md. It goes last, so that nobody is
# told about a file that is not there yet. On the disk it is called latest-<versionCode>.json, see Updater.
set -euo pipefail
cd "$(dirname "$0")/.."
CONFIG=$HOME/.config/drvmode/deploy.env
if [ -f "$CONFIG" ]; then . "$CONFIG"; fi
HOST=${VNLAB_HOST:?Укажите сервер}
KEY=${VNLAB_KEY:?Укажите файл ключа ssh}
DIR=${VNLAB_DIR:?Укажите папку на сервере}
TOKEN=${YADISK_TOKEN_FILE:-$HOME/.config/drvmode/yadisk_token}
[ -s "$TOKEN" ] || { echo "Нет токена Яндекс Диска: $TOKEN" >&2; exit 1; }
API=https://cloud-api.yandex.net/v1/disk
FOLDER=$(sed -n 's/.*String FOLDER = "\(.*\)";/\1/p' src/com/haval/modebar/Updater.java)
TOOLS=${TOOLS:-$HOME/.cache/haval/tools}
SDK=$TOOLS/deb/usr/lib/android-sdk/build-tools/debian
LIBS=$(find "$TOOLS/deb/usr/lib" -name '*.so*' -printf '%h\n' | sort -u | paste -sd:)
# Installed copies accept only this key (modebar.jks).
SIGNER=5378440a
SITE=https://vnlab.ru/drvmode
APK=OneTap-v$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml).apk
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

"$TOOLS/jdk/bin/java" -Xmx200m -jar "$SDK/apksigner.jar" verify --min-sdk-version 28 --print-certs "$APK" > "$WORK/certs"
grep -q "SHA-256 digest: $SIGNER" "$WORK/certs" || { echo 'APK подписан другим ключом' >&2; exit 1; }
LD_LIBRARY_PATH=$LIBS "$SDK/aapt2" dump badging "$APK" > "$WORK/badging"
NAME=$(python3 -I - "$WORK" CHANGELOG.md "$APK" <<'PY'
import hashlib, json, re, sys
work, changelog, apk = sys.argv[1:]
code, version = re.search(r"name='com\.haval\.modebar' versionCode='(\d+)' versionName='([\d.]+)'", open(work + '/badging').read()).groups()
section = re.search(r'^## ' + re.escape(version) + r' .*?\n(.*?)(?=^## |\Z)', open(changelog).read(), re.S | re.M)
notes = re.findall(r'^- (.+)$', section.group(1), re.M) if section else []
if not notes:
    sys.exit('В CHANGELOG.md нет версии ' + version)
data = open(apk, 'rb').read()
name = apk
json.dump({'versionCode': int(code), 'versionName': version, 'file': name, 'size': len(data),
           'sha256': hashlib.sha256(data).hexdigest(), 'notes': notes},
          open(work + '/latest.json', 'w'), ensure_ascii=False, indent=2)
print(name)
PY
)
cp "$APK" "$WORK/$NAME"

# From a file: a token among the arguments could be read by every user of this computer.
(umask 077; printf 'Authorization: OAuth %s\n' "$(cat "$TOKEN")" > "$WORK/auth")
href() { python3 -I -c 'import json, sys; print(json.load(sys.stdin)["href"])'; }
from_disk() {
    local to
    to=$(curl -fsS -m 30 -G --data-urlencode "public_key=$FOLDER" --data-urlencode "path=/$1" \
        "$API/public/resources/download" | href) && curl -fsSL -m 300 "$to"
}
to_disk() {
    local to
    to=$(curl -fsS -m 30 -G -H @"$WORK/auth" --data-urlencode "path=app:/$2" --data-urlencode overwrite=true \
        "$API/resources/upload" | href)
    curl -fsS -m 300 -T "$1" "$to"
    # The disk may need a moment after it has taken the file.
    for _ in 1 2 3 4 5; do
        if from_disk "$2" 2>/dev/null | cmp -s - "$1"; then echo "Яндекс Диск: $2"; return; fi
        sleep 3
    done
    echo "Яндекс Диск отдаёт другой файл: $2" >&2
    exit 1
}
CODE=$(python3 -I -c 'import json, sys; print(json.load(open(sys.argv[1]))["versionCode"])' "$WORK/latest.json")
to_disk "$WORK/$NAME" "$NAME"
to_disk "$WORK/latest.json" "latest-$CODE.json"

tar -c -C "$WORK" "$NAME" latest.json | ssh -i "$KEY" -o IdentitiesOnly=yes "$HOST" "set -eu
sudo mkdir -p $DIR/new
sudo tar -x --no-same-owner -C $DIR/new
sudo chmod -R u=rwX,go=rX $DIR
sudo mv $DIR/new/$NAME $DIR/$NAME
sudo mv $DIR/new/latest.json $DIR/latest.json
sudo rmdir $DIR/new"
# What the site really hands out.
curl -fsS -m 30 "$SITE/latest.json" | cmp - "$WORK/latest.json"
curl -fsS -m 60 "$SITE/$NAME" | cmp - "$APK"
echo "Выложено: $SITE/$NAME"
