#!/bin/bash
# Puts the built DrvMode-F7-<version>.apk on vnlab.ru/drvmode, from where installed copies update themselves:
#   deploy/publish.sh
# Where to put it is not in the repository: VNLAB_HOST (user@server), VNLAB_KEY (file of the ssh key) and VNLAB_DIR
# (folder the site hands out) come from the environment or from ~/.config/drvmode/deploy.env.
# latest.json is made from the APK itself and from its section of CHANGELOG.md. It goes last, so that nobody is
# told about a file that is not there yet.
set -euo pipefail
cd "$(dirname "$0")/.."
CONFIG=$HOME/.config/drvmode/deploy.env
if [ -f "$CONFIG" ]; then . "$CONFIG"; fi
HOST=${VNLAB_HOST:?Укажите сервер}
KEY=${VNLAB_KEY:?Укажите файл ключа ssh}
DIR=${VNLAB_DIR:?Укажите папку на сервере}
TOOLS=${TOOLS:-$HOME/.cache/haval/tools}
SDK=$TOOLS/deb/usr/lib/android-sdk/build-tools/debian
LIBS=$(find "$TOOLS/deb/usr/lib" -name '*.so*' -printf '%h\n' | sort -u | paste -sd:)
# Installed copies accept only this key (modebar.jks).
SIGNER=5378440a
SITE=https://vnlab.ru/drvmode
APK=DrvMode-F7-$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml).apk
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
name = 'DrvMode-F7-%s.apk' % version
json.dump({'versionCode': int(code), 'versionName': version, 'file': name, 'size': len(data),
           'sha256': hashlib.sha256(data).hexdigest(), 'notes': notes},
          open(work + '/latest.json', 'w'), ensure_ascii=False, indent=2)
print(name)
PY
)
cp "$APK" "$WORK/$NAME"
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
