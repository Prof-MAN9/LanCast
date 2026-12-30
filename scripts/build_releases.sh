#!/usr/bin/env bash
set -euo pipefail

# Builds signed debug APKs split by ABI (arm64-v8a, armeabi-v7a, x86_64, universal),
# replaces all previous APK artifacts inside releases/, and updates SHA256SUMS.txt + README.md.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
GRADLE_FILE="$ROOT_DIR/app/build.gradle.kts"
OUT_DIR="$ROOT_DIR/app/build/outputs/apk/debug"
RELEASES_DIR="$ROOT_DIR/releases"

VERSION_NAME="$(sed -nE 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/p' "$GRADLE_FILE" | head -n 1)"
VERSION_CODE="$(sed -nE 's/^[[:space:]]*versionCode[[:space:]]*=[[:space:]]*([0-9]+).*/\1/p' "$GRADLE_FILE" | head -n 1)"

if [[ -z "$VERSION_NAME" || -z "$VERSION_CODE" ]]; then
  echo "ERROR: Could not read versionName/versionCode from app/build.gradle.kts" >&2
  exit 1
fi

echo "==> Building LanCast v${VERSION_NAME} (build ${VERSION_CODE}) split debug APKs..."

# Ensure debug.keystore matches the project's signing certificate (needed in fresh CI checkouts).
if [[ ! -f "$ROOT_DIR/debug.keystore" ]]; then
  if [[ -f "$ROOT_DIR/debug.keystore.base64" ]]; then
    echo "==> Restoring debug.keystore from debug.keystore.base64"
    tr -d '\r\n' < "$ROOT_DIR/debug.keystore.base64" | base64 -d > "$ROOT_DIR/debug.keystore"
  else
    echo "==> WARNING: debug.keystore and debug.keystore.base64 missing; generating a temporary debug keystore"
    keytool -genkeypair -v \
      -keystore "$ROOT_DIR/debug.keystore" \
      -storepass android -alias androiddebugkey -keypass android \
      -keyalg RSA -keysize 2048 -validity 10000 \
      -dname "CN=Android Debug,O=Android,C=US"
  fi
fi

# Clean stale debug split outputs so we only pick up freshly compiled APKs.
rm -rf "$OUT_DIR"

(
  cd "$ROOT_DIR"
  chmod +x ./gradlew
  ./gradlew :app:assembleDebug -PenableAbiSplits=true -PminifyDebug=true --console=plain
)

ABIS=("arm64-v8a" "armeabi-v7a" "x86_64" "universal")
for abi in "${ABIS[@]}"; do
  src="$OUT_DIR/app-${abi}-debug.apk"
  if [[ ! -f "$src" ]]; then
    echo "ERROR: Expected APK not found: $src" >&2
    ls -la "$OUT_DIR" >&2 || true
    exit 1
  fi
done

mkdir -p "$RELEASES_DIR"

# Purge old compiled APKs and checksums only after the new build succeeds.
rm -f "$RELEASES_DIR"/*.apk "$RELEASES_DIR/SHA256SUMS.txt"

for abi in "${ABIS[@]}"; do
  cp "$OUT_DIR/app-${abi}-debug.apk" "$RELEASES_DIR/LanCast-v${VERSION_NAME}-${abi}-debug.apk"
done

format_size() {
  local bytes="$1"
  awk -v b="$bytes" 'BEGIN {
    if (b >= 1048576) printf "%.1f MB", b / 1048576;
    else printf "%.1f KB", b / 1024;
  }'
}

ARM64_FILE="LanCast-v${VERSION_NAME}-arm64-v8a-debug.apk"
ARM32_FILE="LanCast-v${VERSION_NAME}-armeabi-v7a-debug.apk"
X86_64_FILE="LanCast-v${VERSION_NAME}-x86_64-debug.apk"
UNIV_FILE="LanCast-v${VERSION_NAME}-universal-debug.apk"

ARM64_SIZE="$(format_size "$(stat -c%s "$RELEASES_DIR/$ARM64_FILE")")"
ARM32_SIZE="$(format_size "$(stat -c%s "$RELEASES_DIR/$ARM32_FILE")")"
X86_64_SIZE="$(format_size "$(stat -c%s "$RELEASES_DIR/$X86_64_FILE")")"
UNIV_SIZE="$(format_size "$(stat -c%s "$RELEASES_DIR/$UNIV_FILE")")"
BUILD_DATE="$(date -u '+%Y-%m-%d %H:%M UTC')"

(
  cd "$RELEASES_DIR"
  sha256sum "$ARM64_FILE" "$ARM32_FILE" "$X86_64_FILE" "$UNIV_FILE" > SHA256SUMS.txt
)

cat > "$RELEASES_DIR/README.md" <<EOF
# LanCast Releases

Latest compiled build: **v${VERSION_NAME}** (version code **${VERSION_CODE}**)  
Built: **${BUILD_DATE}**  
Signing: **Debug-signed** (consistent project debug certificate for seamless sideload upgrades)

> **Note**: Releases are only compiled on request (or via the manual **Build Release APKs** button in GitHub Actions). Each new build deletes and replaces the previous version's APKs in this folder.

## Which APK should I download?

| File | Size | Best for |
| --- | ---: | --- |
| \`${ARM64_FILE}\` | ${ARM64_SIZE} | Modern 64-bit Android phones and tablets (recommended for most devices) |
| \`${ARM32_FILE}\` | ${ARM32_SIZE} | Older 32-bit ARM (\`armhf\` / \`armv7\`) phones, Android TV boxes, and tablets |
| \`${X86_64_FILE}\` | ${X86_64_SIZE} | 64-bit x86 emulators and Intel/AMD Chromebooks |
| \`${UNIV_FILE}\` | ${UNIV_SIZE} | Universal fallback if you are unsure which CPU architecture your device uses |

## Verify download integrity

\`\`\`bash
cd releases && sha256sum -c SHA256SUMS.txt
\`\`\`
EOF

echo "==> Release folder updated:"
ls -lh "$RELEASES_DIR"

if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
  {
    echo "### LanCast Releases Updated — v${VERSION_NAME} (code ${VERSION_CODE})"
    echo ""
    echo "| File | Size |"
    echo "| --- | ---: |"
    echo "| \`${ARM64_FILE}\` | ${ARM64_SIZE} |"
    echo "| \`${ARM32_FILE}\` | ${ARM32_SIZE} |"
    echo "| \`${X86_64_FILE}\` | ${X86_64_SIZE} |"
    echo "| \`${UNIV_FILE}\` | ${UNIV_SIZE} |"
    echo ""
    echo "Built ${BUILD_DATE} (debug-signed). Previous APKs in \`releases/\` were replaced."
  } >> "$GITHUB_STEP_SUMMARY"
fi
