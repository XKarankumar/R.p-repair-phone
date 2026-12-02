#!/usr/bin/env bash
set -euo pipefail

trap 'echo "::error::Android SDK setup failed at line $LINENO (exit code $?)"' ERR

echo "=== Android SDK Setup & Verification ==="
java -version 2>&1 || {
  echo "::error::Java (JDK) is not available on PATH. Ensure actions/setup-java runs before Android SDK setup."
  exit 1
}

for tool in curl unzip grep sort awk; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "::error::Required CLI tool '$tool' is not installed on the runner."
    exit 1
  fi
done

ensure_writable_dir() {
  local dir="$1"
  if [ -d "$dir" ]; then
    if [ -w "$dir" ]; then
      return 0
    fi
    if command -v sudo >/dev/null 2>&1 && sudo -n true 2>/dev/null; then
      sudo -n chown -R "$(id -u):$(id -g)" "$dir" 2>/dev/null || true
      [ -w "$dir" ] && return 0
    fi
    return 1
  else
    if mkdir -p "$dir" 2>/dev/null; then
      return 0
    fi
    if command -v sudo >/dev/null 2>&1 && sudo -n true 2>/dev/null; then
      sudo -n mkdir -p "$dir" 2>/dev/null || true
      sudo -n chown -R "$(id -u):$(id -g)" "$dir" 2>/dev/null || true
      [ -d "$dir" ] && [ -w "$dir" ] && return 0
    fi
    return 1
  fi
}

CANDIDATE_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
if ensure_writable_dir "$CANDIDATE_ROOT"; then
  SDK_ROOT="$CANDIDATE_ROOT"
else
  echo "Candidate SDK directory '$CANDIDATE_ROOT' is not writable; falling back to '$HOME/android-sdk'."
  SDK_ROOT="$HOME/android-sdk"
  mkdir -p "$SDK_ROOT"
fi

if ! ensure_writable_dir "$SDK_ROOT/licenses"; then
  echo "SDK licenses directory '$SDK_ROOT/licenses' is not writable; falling back to '$HOME/android-sdk'."
  SDK_ROOT="$HOME/android-sdk"
  mkdir -p "$SDK_ROOT/licenses"
fi

echo "Selected SDK_ROOT=$SDK_ROOT"

find_working_sdkmanager() {
  local root="$1"
  local candidate
  for candidate in \
    "$root/cmdline-tools/latest/bin/sdkmanager" \
    "$root/cmdline-tools/bin/sdkmanager" \
    "$root"/cmdline-tools/*/bin/sdkmanager; do
    if [ -x "$candidate" ]; then
      if "$candidate" --sdk_root="$root" --version >/dev/null 2>&1; then
        echo "$candidate"
        return 0
      fi
    fi
  done
  return 1
}

SDK_MANAGER=""
if SDK_MANAGER="$(find_working_sdkmanager "$SDK_ROOT")"; then
  echo "Found working sdkmanager: $SDK_MANAGER (version: $("$SDK_MANAGER" --sdk_root="$SDK_ROOT" --version 2>/dev/null | head -n 1))"
else
  echo "No working cmdline-tools sdkmanager found under '$SDK_ROOT'. Installing official Android Command Line Tools..."
  TMP_DIR="$(mktemp -d)"
  trap 'rm -rf "$TMP_DIR"' EXIT

  REPO_XML="$TMP_DIR/repository2-1.xml"
  curl -fsSL --retry 3 --retry-delay 2 \
    "https://dl.google.com/android/repository/repository2-1.xml" \
    -o "$REPO_XML"

  CMDLINE_ZIP="$(
    grep -oE 'commandlinetools-linux-[0-9]+_latest\.zip' "$REPO_XML" \
      | sort -u \
      | awk -F'[-_]' '{print $3 "\t" $0}' \
      | sort -n \
      | tail -n 1 \
      | cut -f2
  )"

  if [ -z "$CMDLINE_ZIP" ]; then
    echo "::error::Failed to parse latest commandlinetools-linux-*_latest.zip from Google Android repository manifest."
    exit 1
  fi

  CMDLINE_URL="https://dl.google.com/android/repository/${CMDLINE_ZIP}"
  echo "Downloading $CMDLINE_URL ..."
  curl -fsSL --retry 3 --retry-delay 2 "$CMDLINE_URL" -o "$TMP_DIR/$CMDLINE_ZIP"

  rm -rf "$TMP_DIR/unzipped"
  unzip -q "$TMP_DIR/$CMDLINE_ZIP" -d "$TMP_DIR/unzipped"

  if [ ! -x "$TMP_DIR/unzipped/cmdline-tools/bin/sdkmanager" ]; then
    echo "::error::Extracted archive '$CMDLINE_ZIP' did not contain cmdline-tools/bin/sdkmanager."
    exit 1
  fi

  mkdir -p "$SDK_ROOT/cmdline-tools"
  rm -rf "$SDK_ROOT/cmdline-tools/latest"
  mv "$TMP_DIR/unzipped/cmdline-tools" "$SDK_ROOT/cmdline-tools/latest"
  chmod -R +x "$SDK_ROOT/cmdline-tools/latest/bin"

  SDK_MANAGER="$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager"
  if ! "$SDK_MANAGER" --sdk_root="$SDK_ROOT" --version >/dev/null 2>&1; then
    echo "::error::Newly installed sdkmanager at '$SDK_MANAGER' failed to execute under current JDK."
    "$SDK_MANAGER" --sdk_root="$SDK_ROOT" --version || true
    exit 1
  fi
  echo "Installed cmdline-tools sdkmanager version: $("$SDK_MANAGER" --sdk_root="$SDK_ROOT" --version | head -n 1)"
fi

SDK_MANAGER_BIN_DIR="$(dirname "$SDK_MANAGER")"

export ANDROID_HOME="$SDK_ROOT"
export ANDROID_SDK_ROOT="$SDK_ROOT"
export PATH="$SDK_MANAGER_BIN_DIR:$SDK_ROOT/platform-tools:$PATH"

if [ -n "${GITHUB_ENV:-}" ]; then
  {
    echo "ANDROID_HOME=$SDK_ROOT"
    echo "ANDROID_SDK_ROOT=$SDK_ROOT"
  } >> "$GITHUB_ENV"
fi

if [ -n "${GITHUB_PATH:-}" ]; then
  {
    echo "$SDK_MANAGER_BIN_DIR"
    echo "$SDK_ROOT/platform-tools"
  } >> "$GITHUB_PATH"
fi

echo "Accepting Android SDK licenses..."
(yes || true) | "$SDK_MANAGER" --sdk_root="$SDK_ROOT" --licenses >/dev/null

if [ ! -s "$SDK_ROOT/licenses/android-sdk-license" ]; then
  echo "::error::Android SDK license file '$SDK_ROOT/licenses/android-sdk-license' was not created."
  exit 1
fi

PACKAGES_TO_INSTALL=()
[ -x "$SDK_ROOT/platform-tools/adb" ] || PACKAGES_TO_INSTALL+=("platform-tools")
[ -f "$SDK_ROOT/platforms/android-36/android.jar" ] || PACKAGES_TO_INSTALL+=("platforms;android-36")
[ -f "$SDK_ROOT/platforms/android-36.1/android.jar" ] || PACKAGES_TO_INSTALL+=("platforms;android-36.1")
[ -x "$SDK_ROOT/build-tools/36.0.0/aapt2" ] || PACKAGES_TO_INSTALL+=("build-tools;36.0.0")

if [ "${#PACKAGES_TO_INSTALL[@]}" -gt 0 ]; then
  echo "Installing required Android SDK packages: ${PACKAGES_TO_INSTALL[*]}"
  (yes || true) | "$SDK_MANAGER" --sdk_root="$SDK_ROOT" --install "${PACKAGES_TO_INSTALL[@]}"
else
  echo "All required Android SDK packages are already present."
fi

for required_path in \
  "$SDK_ROOT/platform-tools/adb" \
  "$SDK_ROOT/platforms/android-36/android.jar" \
  "$SDK_ROOT/platforms/android-36.1/android.jar" \
  "$SDK_ROOT/build-tools/36.0.0/aapt2"; do
  if [ ! -e "$required_path" ]; then
    echo "::error::Expected Android SDK artifact missing after installation: $required_path"
    exit 1
  fi
done

echo "=== Android SDK Verification Passed ==="
echo "ANDROID_HOME=$ANDROID_HOME"
echo "ANDROID_SDK_ROOT=$ANDROID_SDK_ROOT"
echo "sdkmanager=$SDK_MANAGER"
ls -1 "$SDK_ROOT/platforms" "$SDK_ROOT/build-tools"
