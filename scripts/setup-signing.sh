#!/usr/bin/env bash
# Run once on a trusted machine with authenticated GitHub CLI, Python and JDK.
set -euo pipefail
umask 077
repo=The-Power-0/PowerArena
secret=POWERARENA_RELEASE_SIGNING
dir="${HOME}/.config/powerarena-signing"
for tool in gh python3 keytool; do command -v "$tool" >/dev/null || { echo "Missing $tool"; exit 1; }; done
gh auth status
existing="$(gh secret list --repo "$repo" --json name --jq '.[].name')"
if grep -Fxq "$secret" <<< "$existing"; then
    echo "Signing secret already exists. Refusing to replace it."
    exit 1
fi
mkdir -p "$dir"
chmod 700 "$dir"
export ARENA_SIGNING_DIR="$dir"
python3 - <<'PY'
import os, json, secrets, subprocess, base64
from pathlib import Path
d=Path(os.environ["ARENA_SIGNING_DIR"])
j=d/"signing.json"; k=d/"powerarena.p12"
if j.exists():
    print("Using existing local signing backup.")
    if not k.exists():
        raise SystemExit("Missing backup keystore; restore it before retrying.")
else:
    if k.exists():
        raise SystemExit("Keystore exists without password backup; refusing to overwrite.")
    password=secrets.token_urlsafe(32)
    env=dict(os.environ,ARENA_KEY_PASSWORD=password)
    subprocess.run(["keytool","-genkeypair","-alias","powerarena","-keyalg","RSA","-keysize","3072","-validity","10000",
                    "-storetype","PKCS12","-keystore",str(k),"-storepass:env","ARENA_KEY_PASSWORD",
                    "-dname","CN=PowerArena Release"],env=env,check=True)
    with j.open("x") as f:
        json.dump({"keystore":base64.b64encode(k.read_bytes()).decode(),"password":password},f)
    print("Created dedicated release key and private backup.")
PY
gh secret set "$secret" --repo "$repo" < "$dir/signing.json"
echo "Signing secret configured. Keep $dir backed up securely. Never commit or share it."
echo "Run: gh workflow run android-release.yml --repo $repo --ref main"
