#!/data/data/com.termux/files/usr/bin/bash
# Install the small, offline Telugu + English speech model and its Android runtime.
set -Eeuo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
mkdir -p "$ROOT/android-arm64"
MODEL="$ROOT/shruti-telugu.cact"
RUNTIME="$ROOT/android-arm64/cactus.new"
MODEL_URL="https://huggingface.co/udgamlabs/shruti-telugu/resolve/main/shruti-telugu.cact"
MODEL_SHA="197166720f32163bc2102ebf9dc0374d51ec9928175649071da92d943cca0d9e"
RUNTIME_URL="https://huggingface.co/Cactus-Compute/cactus/resolve/1a028f5a3972b67dd8d8752f882113d475e7ec4c/releases/4.0.0/android-arm64/cactus"
RUNTIME_SHA="4bd788304d9344663d95dec70f076a1ddef8a12f7bd968ce95dcb3ad9850204c"

download_verified() {
    local url="$1" destination="$2" expected="$3" temporary
    temporary="${destination}.download"
    if [ -f "$destination" ] && printf '%s  %s\n' "$expected" "$destination" | sha256sum -c - >/dev/null 2>&1; then
        echo "[OK] Verified existing $(basename "$destination")."
        return 0
    fi
    rm -f "$temporary"
    echo "[INFO] Downloading $(basename "$destination")..."
    curl -fL --retry 4 --retry-delay 2 "$url" -o "$temporary"
    printf '%s  %s\n' "$expected" "$temporary" | sha256sum -c -
    mv "$temporary" "$destination"
    echo "[OK] Installed and verified $(basename "$destination")."
}

download_verified "$RUNTIME_URL" "$RUNTIME" "$RUNTIME_SHA"
chmod 755 "$RUNTIME"
download_verified "$MODEL_URL" "$MODEL" "$MODEL_SHA"
echo "[OK] Offline Telugu + English speech recognition is ready."
