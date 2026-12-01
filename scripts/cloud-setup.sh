#!/usr/bin/env bash
# YAPT — Android build environment setup script (issue #419)
#
# Makes Android Gradle builds work in Linux cloud sessions and macOS local worktrees:
#   1. Installs the Android SDK (cmdline-tools + the compileSdk platform +
#      build-tools + platform-tools)
#      — needs dl.google.com, which must be allowlisted in the environment's
#        Network access -> Custom -> Allowed domains.
#   2. Points Gradle at that SDK.
#   3. On Linux, seeds the Gradle wrapper's dist cache from the pre-installed
#      Gradle so `./gradlew` can start (the pinned wrapper version is fetched
#      from a GitHub release asset that the cloud-session proxy blocks).
#
# Dependency artifacts (AGP, androidx) still resolve over the network from
# maven.google.com / Maven Central, which are reachable — so builds run online,
# not with --offline. Only the wrapper's own Gradle distribution is blocked.
#
# Idempotent: safe to re-run when the environment cache is rebuilt.
set -euo pipefail

HOST_OS="$(uname -s)"
HOST_ARCH="$(uname -m)"
case "$HOST_OS" in
  Darwin)
    DEFAULT_ANDROID_HOME="$HOME/Library/Android/sdk"
    case "$HOST_ARCH" in
      arm64 | aarch64) CMDLINE_TOOLS_PLATFORM="mac_arm64" ;;
      x86_64 | amd64) CMDLINE_TOOLS_PLATFORM="mac_x86_64" ;;
      *)
        echo "!!! unsupported macOS architecture: $HOST_ARCH" >&2
        exit 1
        ;;
    esac
    ;;
  Linux)
    CMDLINE_TOOLS_PLATFORM="linux"
    if [ -w /opt/android-sdk ] || { [ ! -e /opt/android-sdk ] && [ -w /opt ]; }; then
      DEFAULT_ANDROID_HOME="/opt/android-sdk"
    else
      DEFAULT_ANDROID_HOME="$HOME/Android/Sdk"
    fi
    ;;
  *)
    echo "!!! unsupported platform: $HOST_OS" >&2
    exit 1
    ;;
esac
ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$DEFAULT_ANDROID_HOME}}"
# Bootstrap build of the command-line tools. sdkmanager only sees packages that
# existed when it was built, so a stale pin silently hides new platforms (a 2023
# build can't find `platforms;android-37.0`, released June 2026 — #544). This pin
# therefore bootstraps the managed SDK and remains the safe fallback while an
# older user-owned `cmdline-tools;latest` is preserved in place.
CMDLINE_TOOLS_BUILD="15859902"
CMDLINE_TOOLS_URL="https://dl.google.com/android/repository/commandlinetools-${CMDLINE_TOOLS_PLATFORM}-\
${CMDLINE_TOOLS_BUILD}_latest.zip"
# The platform package is derived from compileSdk below so it can't drift from the
# build; only build-tools is pinned, to the AGP-required revision (AGP 9.3.1 -> 35.0.0).
BUILD_TOOLS_VERSION="35.0.0"

tmp=""
sdk_log=""
cleanup() {
  if [ -n "$tmp" ]; then
    rm -rf "$tmp"
  fi
  if [ -n "$sdk_log" ]; then
    rm -f "$sdk_log"
  fi
}
trap cleanup EXIT

echo "==> Android SDK -> $ANDROID_HOME"
export ANDROID_HOME ANDROID_SDK_ROOT="$ANDROID_HOME"

# `|| true` so a missing app/build.gradle.kts reaches the check below instead of
# aborting the script silently on pipefail — that's the case the check exists for.
# Two forms are accepted: the integer `compileSdk = 37`, or AGP 9's block form
# `compileSdk { version = release(37) { minorApiLevel = 1 } }` used when a dependency's
# AAR metadata demands a minor API level (Compose 1.13 needs 37.1+).
COMPILE_SDK="$(sed -nE 's/^[[:space:]]*compileSdk[[:space:]]*=[[:space:]]*([0-9]+).*/\1/p' \
  app/build.gradle.kts 2>/dev/null | head -1 || true)"
COMPILE_SDK_MINOR=""
if [ -z "$COMPILE_SDK" ]; then
  COMPILE_SDK="$(sed -nE 's/.*version[[:space:]]*=[[:space:]]*release\(([0-9]+)\).*/\1/p' \
    app/build.gradle.kts 2>/dev/null | head -1 || true)"
  COMPILE_SDK_MINOR="$(sed -nE 's/^[[:space:]]*minorApiLevel[[:space:]]*=[[:space:]]*([0-9]+).*/\1/p' \
    app/build.gradle.kts 2>/dev/null | head -1 || true)"
fi
if [ -z "$COMPILE_SDK" ]; then
  echo "!!! could not read compileSdk from app/build.gradle.kts — run this from the repo root" >&2
  exit 1
fi
BASE_PACKAGES=("platform-tools" "build-tools;${BUILD_TOOLS_VERSION}")

# Older revisions of this script unzipped the tools straight into the managed
# /opt cache's cmdline-tools/latest, leaving no package.xml for sdkmanager to
# upgrade. Only that repo-owned cache is safe to clear automatically: valid
# user-installed SDK tools can also lack package.xml.
if [ "$ANDROID_HOME" = "/opt/android-sdk" ] && [ -d "$ANDROID_HOME/cmdline-tools/latest" ] &&
  [ ! -f "$ANDROID_HOME/cmdline-tools/latest/package.xml" ]; then
  echo "    removing unmanaged cmdline-tools/latest from an earlier setup run"
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
fi

BOOTSTRAP_DIR="$ANDROID_HOME/cmdline-tools/bootstrap-$CMDLINE_TOOLS_BUILD"
if [ ! -x "$BOOTSTRAP_DIR/bin/sdkmanager" ]; then
  echo "    installing bootstrap command-line tools ($CMDLINE_TOOLS_BUILD)"
  tmp="$(mktemp -d)"
  curl -fsSL --retry 3 -o "$tmp/cmdline-tools.zip" "$CMDLINE_TOOLS_URL"
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  rm -rf "$BOOTSTRAP_DIR" "$tmp/unpacked"
  unzip -q "$tmp/cmdline-tools.zip" -d "$tmp/unpacked"
  mv "$tmp/unpacked/cmdline-tools" "$BOOTSTRAP_DIR"
  rm -rf "$tmp"
  tmp=""
else
  echo "    bootstrap command-line tools already present"
fi

for stale_bootstrap_dir in "$ANDROID_HOME"/cmdline-tools/bootstrap-*; do
  if [ -d "$stale_bootstrap_dir" ] && [ "$stale_bootstrap_dir" != "$BOOTSTRAP_DIR" ]; then
    echo "    removing stale bootstrap command-line tools: $stale_bootstrap_dir"
    rm -rf "$stale_bootstrap_dir"
  fi
done

SDKMANAGER="$BOOTSTRAP_DIR/bin/sdkmanager"
accept_licenses() { yes 2>/dev/null | "$SDKMANAGER" --licenses >/dev/null 2>&1 || true; }
sdkmanager_major() {
  "$1" --version 2>/dev/null | sed -nE 's/^([0-9]+).*/\1/p' | head -1 || true
}

LATEST_SDKMANAGER="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
BOOTSTRAP_MAJOR="$(sdkmanager_major "$SDKMANAGER")"
LATEST_MAJOR=""
if [ -x "$LATEST_SDKMANAGER" ]; then
  LATEST_MAJOR="$(sdkmanager_major "$LATEST_SDKMANAGER")"
fi

if [ -n "$BOOTSTRAP_MAJOR" ] && [ -n "$LATEST_MAJOR" ] &&
  [ "$LATEST_MAJOR" -ge "$BOOTSTRAP_MAJOR" ]; then
  SDKMANAGER="$LATEST_SDKMANAGER"
elif [ -x "$LATEST_SDKMANAGER" ] && [ "$ANDROID_HOME" != "/opt/android-sdk" ]; then
  echo "==> Preserving older user-installed cmdline-tools;latest; using the bootstrap tools"
else
  echo "==> Updating to the SDK-managed cmdline-tools;latest"
  accept_licenses
  if ! "$SDKMANAGER" "cmdline-tools;latest" >/dev/null 2>&1; then
    echo "    could not install cmdline-tools;latest — continuing with the bootstrap tools"
  elif [ -x "$LATEST_SDKMANAGER" ]; then
    LATEST_MAJOR="$(sdkmanager_major "$LATEST_SDKMANAGER")"
    if [ -n "$BOOTSTRAP_MAJOR" ] && [ -n "$LATEST_MAJOR" ] &&
      [ "$LATEST_MAJOR" -ge "$BOOTSTRAP_MAJOR" ]; then
      SDKMANAGER="$LATEST_SDKMANAGER"
    else
      echo "    cmdline-tools;latest is older or unreadable — continuing with the bootstrap tools"
    fi
  fi
fi

echo "==> Accepting licenses and installing SDK packages"
accept_licenses
sdk_log="$(mktemp)"

if ! "$SDKMANAGER" "${BASE_PACKAGES[@]}" >"$sdk_log" 2>&1; then
  cat "$sdk_log" >&2
  echo "!!! sdkmanager failed to install: ${BASE_PACKAGES[*]}" >&2
  exit 1
fi

# Starting at API 37, Google stopped publishing a bare `platforms;android-<major>`
# package: only major.minor ids exist (android-37.0, android-37.1, ...). Older majors
# (35, 36) still ship the bare id alongside minors, so this has to be discovered, not
# assumed — `platforms;android-37` fails identically on every channel because it never
# existed anywhere, not because of channel gating (#548 diagnosed this as a channel
# problem and retried with --channel=3; that retry is a no-op for the real failure,
# proven by reproducing the identical "Failed to find package" on stable and canary
# alike). Prefer the bare id when sdkmanager still offers one; otherwise take the lowest
# minor — `<major>.0` is the configuration actually verified to satisfy AGP's integer
# `compileSdk`, and "lowest" stays deterministic as later minors are published.
resolve_platform_pkg() {
  local major="$1"; shift
  local matches bare
  matches="$("$SDKMANAGER" "$@" --list 2>/dev/null | tr -d '\r' \
    | awk -F'|' '{gsub(/^[ \t]+|[ \t]+$/,"",$1); print $1}' \
    | grep -E "^platforms;android-${major}(\.[0-9]+)?\$" | sort -u || true)"
  bare="platforms;android-${major}"
  if printf '%s\n' "$matches" | grep -qxF "$bare"; then
    echo "$bare"
    return
  fi
  printf '%s\n' "$matches" \
    | sed -E "s/^platforms;android-${major}\.([0-9]+)\$/\1 &/" \
    | sort -n | head -1 | cut -d' ' -f2-
}

echo "==> Resolving the compileSdk $COMPILE_SDK${COMPILE_SDK_MINOR:+.$COMPILE_SDK_MINOR} platform package"
PLATFORM_CHANNEL=()
if [ -n "$COMPILE_SDK_MINOR" ]; then
  # An explicit minor names the exact package; the lowest-minor discovery below would
  # pick android-<major>.0, which fails AGP's AAR metadata check for the minor.
  PLATFORM_PKG="platforms;android-${COMPILE_SDK}.${COMPILE_SDK_MINOR}"
else
  PLATFORM_PKG="$(resolve_platform_pkg "$COMPILE_SDK")"
fi
if [ -z "$PLATFORM_PKG" ]; then
  echo "    no match in the stable channel — retrying with --channel=3 (canary)"
  PLATFORM_PKG="$(resolve_platform_pkg "$COMPILE_SDK" --channel=3)"
  PLATFORM_CHANNEL=(--channel=3)
fi

if [ -z "$PLATFORM_PKG" ]; then
  echo "!!! sdkmanager has no platforms;android-${COMPILE_SDK}(.N) package in any channel." >&2
  echo "    Platforms it does offer:" >&2
  "$SDKMANAGER" --channel=3 --list 2>/dev/null | tr -d '\r' \
    | grep -o 'platforms;android-[A-Za-z0-9._-]*' | sort -u | tail -15 | sed 's/^/      /' >&2 || true
else
  echo "    compileSdk $COMPILE_SDK -> $PLATFORM_PKG"
  # The install must use the same channel that resolved $PLATFORM_PKG: sdkmanager
  # defaults to stable, so a package that only resolved via the --channel=3 retry
  # above would otherwise fail to install with the very "Failed to find package"
  # error this script exists to avoid.
  # `${PLATFORM_CHANNEL[@]+"${PLATFORM_CHANNEL[@]}"}` (not the plain `[@]}` form):
  # expanding an empty array under `set -u` is an unbound-variable error on bash
  # <4.4 (still the default /bin/bash on macOS), which would abort the script on
  # the common stable-resolution path where the array is legitimately empty.
  if ! "$SDKMANAGER" "${PLATFORM_CHANNEL[@]+"${PLATFORM_CHANNEL[@]}"}" "$PLATFORM_PKG" >"$sdk_log" 2>&1; then
    cat "$sdk_log" >&2
    echo "!!! sdkmanager failed to install $PLATFORM_PKG" >&2
    PLATFORM_PKG=""
  fi
fi

# Not fatal: with licenses accepted, AGP downloads missing SDK components itself
# during the build. Let the verification build below be the real test rather than
# pre-judging it here.
if [ -z "$PLATFORM_PKG" ] || [ ! -d "$ANDROID_HOME/platforms/${PLATFORM_PKG#platforms;}" ]; then
  echo "    WARNING: the compileSdk $COMPILE_SDK platform is not installed; continuing so AGP" >&2
  echo "             can try to fetch it during the build." >&2
fi

# Let this repo's Gradle build find the SDK even if ANDROID_HOME isn't exported
# into the session shell. (Belt-and-suspenders: prefer setting ANDROID_HOME as an
# environment variable in the environment config so it survives repo re-clones.)
if [ -f settings.gradle.kts ] || [ -f settings.gradle ] || [ -f build.gradle.kts ]; then
  if ! grep -qs '^sdk.dir=' local.properties 2>/dev/null; then
    echo "sdk.dir=$ANDROID_HOME" >> local.properties
    echo "==> wrote sdk.dir to local.properties"
  fi
fi

echo "==> Seeding Gradle wrapper dist so ./gradlew can start (its dist download is proxy-blocked)"
WRAPPER_PROPS="gradle/wrapper/gradle-wrapper.properties"
if [ "$HOST_OS" = "Linux" ] && [ -f "$WRAPPER_PROPS" ]; then
  WRAPPER_VER="$(sed -nE 's#.*gradle-([0-9.]+)-(bin|all)\.zip.*#\1#p' "$WRAPPER_PROPS" | head -1)"
  PRE_GRADLE="$(command -v gradle || true)"
  [ -n "$PRE_GRADLE" ] && PRE_GRADLE_HOME="$(dirname "$(dirname "$(readlink -f "$PRE_GRADLE")")")"

  if [ -n "$WRAPPER_VER" ] && [ -n "${PRE_GRADLE_HOME:-}" ]; then
    # Trigger the wrapper once so it creates the (hash-named) dist dir, then fail
    # fast on the blocked download — we fill that dir in ourselves.
    timeout 60 ./gradlew --version >/dev/null 2>&1 || true
    DIST_PARENT="$HOME/.gradle/wrapper/dists/gradle-${WRAPPER_VER}-bin"
    HASHDIR="$(ls -d "$DIST_PARENT"/*/ 2>/dev/null | head -1 || true)"
    if [ -n "$HASHDIR" ] && [ ! -e "${HASHDIR}gradle-${WRAPPER_VER}-bin.zip.ok" ]; then
      # Seeding only works when the pre-installed Gradle is close enough to the pin.
      # AGP 9 needs Gradle 9, so seeding an older major just swaps "can't download the
      # wrapper dist" for a confusing "minimum supported Gradle version" build failure.
      # `|| true`: if `gradle --version` itself fails, fall through to the mismatch
      # message with an empty version rather than dying silently on pipefail.
      PRE_GRADLE_VER="$("$PRE_GRADLE" --version 2>/dev/null | sed -nE 's/^Gradle[[:space:]]+([0-9.]+).*/\1/p' | head -1 || true)"
      if [ "${PRE_GRADLE_VER%%.*}" != "${WRAPPER_VER%%.*}" ]; then
        echo "!!! pre-installed Gradle is ${PRE_GRADLE_VER:-unknown}, wrapper pins $WRAPPER_VER" >&2
        echo "    Seeding across major versions would break the build instead of fixing it." >&2
        echo "    Allowlist the wrapper's download hosts (services.gradle.org," >&2
        echo "    downloads.gradle.org, release-assets.githubusercontent.com) in the" >&2
        echo "    environment's network config, or use an image with Gradle ${WRAPPER_VER%%.*}.x." >&2
        exit 1
      fi
      rm -f "${HASHDIR}"*.lck "${HASHDIR}"*.part
      rm -rf "${HASHDIR}gradle-${WRAPPER_VER}"
      cp -a "$PRE_GRADLE_HOME" "${HASHDIR}gradle-${WRAPPER_VER}"
      touch "${HASHDIR}gradle-${WRAPPER_VER}-bin.zip.ok"
      echo "    seeded ${HASHDIR}gradle-${WRAPPER_VER} from $PRE_GRADLE_HOME"
      echo "    NOTE: ./gradlew will report the pre-installed Gradle's version"
      echo "          (a patch off the pinned $WRAPPER_VER); CI still uses the pinned build."
    else
      echo "    wrapper dist already seeded or download succeeded"
    fi
  else
    echo "    skipped (no pinned wrapper version or no pre-installed gradle found)"
  fi
elif [ "$HOST_OS" != "Linux" ]; then
  echo "    skipped (the pre-installed Gradle cache workaround is Linux-only)"
fi

echo "==> Verifying: ./gradlew compileDebugKotlin"
# Online build: dependency artifacts (AGP, androidx) resolve from
# maven.google.com / Maven Central. Do NOT use --offline here — on a cold
# dependency cache it blocks AGP resolution and fails.
./gradlew compileDebugKotlin -q >/dev/null && echo "OK — Android build works"
