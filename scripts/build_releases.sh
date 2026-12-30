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
RELEASE_CHANNEL="${RELEASE_CHANNEL:-beta}"
RELEASE_CHANNEL_DISPLAY="$(awk -v s="$RELEASE_CHANNEL" 'BEGIN { print toupper(substr(s,1,1)) substr(s,2) }')"
TAG_SUFFIX=""
if [[ -n "$RELEASE_CHANNEL" ]]; then
  TAG_SUFFIX="-${RELEASE_CHANNEL}"
fi

if [[ -z "$VERSION_NAME" || -z "$VERSION_CODE" ]]; then
  echo "ERROR: Could not read versionName/versionCode from app/build.gradle.kts" >&2
  exit 1
fi

echo "==> Building LanCast v${VERSION_NAME}${TAG_SUFFIX} (build ${VERSION_CODE}) split debug APKs..."

CREATED_KEYSTORE=0
cleanup_keystore() {
  if [[ "$CREATED_KEYSTORE" -eq 1 && -f "$ROOT_DIR/debug.keystore" ]]; then
    rm -f "$ROOT_DIR/debug.keystore"
  fi
}
trap cleanup_keystore EXIT

# Ensure debug.keystore matches the project's signing certificate (needed in fresh CI checkouts).
if [[ ! -f "$ROOT_DIR/debug.keystore" ]]; then
  if [[ -f "$ROOT_DIR/debug.keystore.base64" ]]; then
    echo "==> Restoring debug.keystore from debug.keystore.base64"
    tr -d '\r\n' < "$ROOT_DIR/debug.keystore.base64" | base64 -d > "$ROOT_DIR/debug.keystore"
    CREATED_KEYSTORE=1
  else
    echo "==> WARNING: debug.keystore and debug.keystore.base64 missing; generating a temporary debug keystore"
    keytool -genkeypair -v \
      -keystore "$ROOT_DIR/debug.keystore" \
      -storepass android -alias androiddebugkey -keypass android \
      -keyalg RSA -keysize 2048 -validity 10000 \
      -dname "CN=Android Debug,O=Android,C=US"
    CREATED_KEYSTORE=1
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

# Purge ALL old files in releases/ only after the new build succeeds so only the new version remains.
rm -f "$RELEASES_DIR"/*.apk "$RELEASES_DIR/SHA256SUMS.txt" "$RELEASES_DIR/README.md"

for abi in "${ABIS[@]}"; do
  cp "$OUT_DIR/app-${abi}-debug.apk" "$RELEASES_DIR/LanCast-v${VERSION_NAME}${TAG_SUFFIX}-${abi}-debug.apk"
done

format_size() {
  local bytes="$1"
  awk -v b="$bytes" 'BEGIN {
    if (b >= 1048576) printf "%.1f MB", b / 1048576;
    else printf "%.1f KB", b / 1024;
  }'
}

ARM64_FILE="LanCast-v${VERSION_NAME}${TAG_SUFFIX}-arm64-v8a-debug.apk"
ARM32_FILE="LanCast-v${VERSION_NAME}${TAG_SUFFIX}-armeabi-v7a-debug.apk"
X86_64_FILE="LanCast-v${VERSION_NAME}${TAG_SUFFIX}-x86_64-debug.apk"
UNIV_FILE="LanCast-v${VERSION_NAME}${TAG_SUFFIX}-universal-debug.apk"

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

Latest compiled build: **v${VERSION_NAME} ${RELEASE_CHANNEL_DISPLAY}** (version code **${VERSION_CODE}**)  
Channel: **${RELEASE_CHANNEL_DISPLAY}** *(supersedes earlier Alpha builds such as v7.0)*  
Built: **${BUILD_DATE}**  
Signing: **Debug-signed** (consistent project debug certificate for seamless sideload upgrades)

> **Note**: Each release build replaces all previous version files in \`releases/\` so only the active release artifacts remain in this directory.

## Highlights in v${VERSION_NAME} ${RELEASE_CHANNEL_DISPLAY}

- **Rotation-aware screen mirroring:** Dynamically resizes capture dimensions when rotating between portrait and landscape or unfolding screens.
- **High-speed local playback & TV discovery:** O(1) \`FileChannel\` range seeking for local media files, parallel SSDP/DLNA device probing, and a 5-minute extraction cache that adapts across Wi-Fi IP changes.
- **Board Studio & theming refresh:** Material You 3 adaptive app icon styling, higher-contrast animated backgrounds, curated typography/presets, and responsive layout polish.
- **Reliability & security fixes:** Eliminates concurrent URL-extraction races, refreshes queued stream/PIN URLs across network changes, fixes audio capture restart races and combined WebRTC/MJPEG bitrate accounting, and prevents video player leaks.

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
    echo "### LanCast Releases Updated — v${VERSION_NAME} ${RELEASE_CHANNEL_DISPLAY} (code ${VERSION_CODE})"
    echo ""
    echo "| File | Size |"
    echo "| --- | ---: |"
    echo "| \`${ARM64_FILE}\` | ${ARM64_SIZE} |"
    echo "| \`${ARM32_FILE}\` | ${ARM32_SIZE} |"
    echo "| \`${X86_64_FILE}\` | ${X86_64_SIZE} |"
    echo "| \`${UNIV_FILE}\` | ${UNIV_SIZE} |"
    echo ""
    echo "Built ${BUILD_DATE} (${RELEASE_CHANNEL_DISPLAY}, debug-signed). Previous APKs in \`releases/\` were replaced."
  } >> "$GITHUB_STEP_SUMMARY"
fi
