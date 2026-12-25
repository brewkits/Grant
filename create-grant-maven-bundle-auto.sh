#!/bin/bash

# Maven Central Bundle Creator for Grant Library
# Version: 1.2.0
# Auto-generates checksums and GPG signatures
#
# Modules are driven by the MODULES array below — add a new module name there
# (and bump its version in its build.gradle.kts) and it is automatically built,
# signed, and bundled. No other change to this script is needed.

set -e

VERSION="3.0.0"
GROUP_PATH="dev/brewkits"
BUNDLE_NAME="grant-v${VERSION}-bundle.jar"
OUTPUT_DIR="maven-central-artifacts/v${VERSION}"

# Every published library module. Keep in sync with settings.gradle.kts
# demo and desktop-harness are applications, not published libraries.
MODULES=(
    grant-core
    grant-compose
    grant-core-koin
    grant-contacts
    grant-calendar
    grant-motion
    grant-bluetooth
    grant-location-always
    grant-location
    grant-gallery
    grant-camera
    grant-tracking
    grant-testing
    grant-bom
    grant-desktop
)

echo "=========================================="
echo "Maven Central Bundle Creator"
echo "Grant Library v${VERSION}"
echo "Modules: ${#MODULES[@]}"
echo "=========================================="
echo ""

# Desktop carries a macOS arm64 native library; other hosts must never ship an empty bridge.
if [ "$(uname -s)" != "Darwin" ] || [ "$(uname -m)" != "arm64" ]; then
    echo "Desktop publication requires an Apple Silicon Mac."
    exit 1
fi

# Preserve the tested Windows DLL across Gradle clean (the download may live under build/).
: "${GRANT_WINDOWS_BRIDGE_DIR:?Set GRANT_WINDOWS_BRIDGE_DIR to the tested Windows CI artifact directory for this commit}"
WINDOWS_BRIDGE_DIR=$(mktemp -d)
trap 'rm -rf "$WINDOWS_BRIDGE_DIR"' EXIT
cp "$GRANT_WINDOWS_BRIDGE_DIR/GrantWindowsBridge.dll" "$WINDOWS_BRIDGE_DIR/GrantWindowsBridge.dll"
# The DLL must be provably built from this commit; verifyDesktopPublication compares this to HEAD.
cp "$GRANT_WINDOWS_BRIDGE_DIR/bridge-source-revision.txt" "$WINDOWS_BRIDGE_DIR/bridge-source-revision.txt"

# Pre-flight checks
echo "🔍 Pre-flight checks..."

if ! command -v gpg &> /dev/null; then
    echo "❌ GPG not installed"
    exit 1
fi

# Keep gpg's own output: a stale keyring lock (for example
# ~/.gnupg/public-keys.d/pubring.db.lock left by a dead process on another hostname) makes
# --list-secret-keys fail, and hiding that error made it look like the key was missing.
if ! GPG_KEYS_OUTPUT=$(gpg --list-secret-keys 2>&1); then
    echo "❌ gpg --list-secret-keys failed:"
    echo "$GPG_KEYS_OUTPUT" | sed 's/^/   /'
    echo "   Check for a stale lock in ~/.gnupg (e.g. public-keys.d/pubring.db.lock) before assuming the key is missing."
    exit 1
fi

if ! echo "$GPG_KEYS_OUTPUT" | grep -q "brewkits\|vietnguyentuan"; then
    echo "❌ No GPG secret key for brewkits/vietnguyentuan in this keyring."
    if echo "$GPG_KEYS_OUTPUT" | grep -qi "error\|lock\|failed"; then
        echo "   gpg reported:"
        echo "$GPG_KEYS_OUTPUT" | grep -i "error\|lock\|failed" | sed 's/^/   /'
    fi
    exit 1
fi

echo "✅ GPG key found"
echo ""

# Step 1: Build and publish
echo "🔨 Building artifacts..."
./gradlew clean

BUILD_TASKS=()
for m in "${MODULES[@]}"; do
    BUILD_TASKS+=(":$m:build")
done
./gradlew "-PgrantWindowsBridgeDir=$WINDOWS_BRIDGE_DIR" "${BUILD_TASKS[@]}"
./gradlew "-PgrantWindowsBridgeDir=$WINDOWS_BRIDGE_DIR" publishAllPublicationsToMavenCentralLocalRepository

echo "✅ Build complete"
echo ""

# Step 2: Generate checksums and signatures
echo "📊 Generating checksums and signatures..."
echo ""

# Save current directory
ROOT_DIR=$(pwd)

for m in "${MODULES[@]}"; do
    STAGING="$ROOT_DIR/$m/build/maven-central-staging/$GROUP_PATH"
    if [ ! -d "$STAGING" ]; then
        echo "  ⚠️  Skipping $m (no staging dir at $STAGING)"
        continue
    fi
    echo "  Module: $m"
    cd "$STAGING"

    find . -type f \( -name "*.jar" -o -name "*.pom" -o -name "*.module" \
        -o -name "*.klib" -o -name "*.aar" -o -name "*.json" -o -name "*.zip" \) \
        ! -name "*.asc" ! -name "*.md5" ! -name "*.sha1" | while read file; do

        filename=$(basename "$file")
        echo "    Processing: $filename"

        # MD5
        [ ! -f "$file.md5" ] && (md5 -q "$file" 2>/dev/null || md5sum "$file" | awk '{print $1}') > "$file.md5"

        # SHA1
        [ ! -f "$file.sha1" ] && shasum -a 1 "$file" | awk '{print $1}' > "$file.sha1"

        # SHA256
        [ ! -f "$file.sha256" ] && shasum -a 256 "$file" | awk '{print $1}' > "$file.sha256"

        # SHA512
        [ ! -f "$file.sha512" ] && shasum -a 512 "$file" | awk '{print $1}' > "$file.sha512"

        # GPG signature
        [ ! -f "$file.asc" ] && gpg --batch --yes --pinentry-mode loopback --armor --detach-sign "$file" 2>/dev/null
    done
done

cd "$ROOT_DIR"

echo ""
echo "✅ Checksums and signatures generated!"
echo ""

# Step 3: Create bundle
echo "📦 Creating bundle..."
echo ""

rm -rf "$OUTPUT_DIR"
mkdir -p "$OUTPUT_DIR"

TEMP_BUNDLE="$OUTPUT_DIR/temp-bundle"
rm -rf "$TEMP_BUNDLE"
mkdir -p "$TEMP_BUNDLE"

for m in "${MODULES[@]}"; do
    STAGING="$m/build/maven-central-staging/$GROUP_PATH"
    if [ ! -d "$STAGING" ]; then
        echo "  ⚠️  Skipping $m (no staging dir)"
        continue
    fi
    echo "  Copying: $m"
    find "$STAGING" -mindepth 1 -maxdepth 1 -type d | while read variant; do
        variant_name=$(basename "$variant")
        mkdir -p "$TEMP_BUNDLE/$GROUP_PATH/$variant_name/$VERSION"
        cp -r "$variant/$VERSION/"* "$TEMP_BUNDLE/$GROUP_PATH/$variant_name/$VERSION/" 2>/dev/null || true
    done
done

echo ""
echo "  Creating ZIP bundle..."
cd "$TEMP_BUNDLE"
zip -q -r "../$BUNDLE_NAME" "$GROUP_PATH/"
cd "$ROOT_DIR"

BUNDLE_SIZE=$(du -h "$OUTPUT_DIR/$BUNDLE_NAME" | awk '{print $1}')
echo ""
echo "✅ Bundle created: $OUTPUT_DIR/$BUNDLE_NAME ($BUNDLE_SIZE)"
echo ""

# Step 4: Verify
echo "🔍 Verifying bundle..."
echo ""

if unzip -l "$OUTPUT_DIR/$BUNDLE_NAME" 2>/dev/null | grep -q "META-INF"; then
    echo "  ❌ ERROR: Bundle contains META-INF"
    exit 1
else
    echo "  ✅ No META-INF directory"
fi

# Sanity check: every module must appear in the bundle.
echo "  Checking module coverage..."
for m in "${MODULES[@]}"; do
    if unzip -l "$OUTPUT_DIR/$BUNDLE_NAME" 2>/dev/null | grep -q "/$m/"; then
        echo "    ✅ $m"
    else
        echo "    ❌ ERROR: $m missing from bundle"
        exit 1
    fi
done

FILE_COUNT=$(unzip -l "$OUTPUT_DIR/$BUNDLE_NAME" 2>/dev/null | tail -1 | awk '{print $2}')
SIG_COUNT=$(unzip -l "$OUTPUT_DIR/$BUNDLE_NAME" 2>/dev/null | grep "\.asc$" | wc -l | xargs)

echo "  📊 Total files: $FILE_COUNT"
echo "  🔐 Signatures: $SIG_COUNT"
echo ""

# Cleanup
rm -rf "$TEMP_BUNDLE"

# Summary
echo "=========================================="
echo "✅ Maven Central bundle ready!"
echo "=========================================="
echo ""
echo "Bundle Details:"
echo "  Location: $OUTPUT_DIR/$BUNDLE_NAME"
echo "  Size: $BUNDLE_SIZE"
echo "  Files: $FILE_COUNT"
echo "  Signatures: $SIG_COUNT"
echo "  Modules: ${#MODULES[@]}"
echo ""
echo "Next Steps:"
echo "  1. Go to: https://central.sonatype.com/"
echo "  2. Login with Sonatype account"
echo "  3. Publishing → Upload via Publisher Portal"
echo "  4. Upload: $BUNDLE_NAME"
echo ""
echo "=========================================="
echo ""
