#!/usr/bin/env bash
# Rebuild the prebuilt native library of the VirtualApp engine module (:virtualapp).
#
# The engine ships prebuilt libva++.so files in virtualapp/src/main/jniLibs so that a normal
# Gradle build does not need the NDK. Run this script after changing files under
# virtualapp/src/main/jni or to verify that the checked-in binaries match the sources.
#
# Requirements: Android NDK r27 (27.3.13750724, the version used for the release build).
# Point ANDROID_NDK_HOME/ANDROID_NDK_ROOT at it, or have it installed under
# "$ANDROID_HOME/ndk/27.3.13750724" (or the newest NDK found in "$ANDROID_HOME/ndk").
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JNI_SRC="${ROOT}/virtualapp/src/main/jni"
OUT_DIR="${ROOT}/virtualapp/src/main/jniLibs"
ABIS=(arm64-v8a armeabi-v7a x86_64)

NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
if [[ -z "${NDK}" ]]; then
    SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
    if [[ -z "${SDK}" && -f "${ROOT}/local.properties" ]]; then
        SDK="$(sed -n 's/^sdk\.dir=//p' "${ROOT}/local.properties" | head -n 1)"
    fi
    if [[ -n "${SDK}" ]]; then
        if [[ -d "${SDK}/ndk/27.3.13750724" ]]; then
            NDK="${SDK}/ndk/27.3.13750724"
        else
            NDK="$(ls -d "${SDK}"/ndk/* 2>/dev/null | sort -V | tail -n 1 || true)"
        fi
    fi
fi

if [[ -z "${NDK}" || ! -x "${NDK}/ndk-build" ]]; then
    echo "error: Android NDK not found (set ANDROID_NDK_HOME or ANDROID_HOME)." >&2
    exit 1
fi

echo "==> Using NDK: ${NDK}"
echo "==> Source:    ${JNI_SRC}"
echo "==> Output:    ${OUT_DIR}"

# ndk-build mishandles project paths containing spaces, so copy the sources to a temporary
# space-free directory and build there.
WORK="$(mktemp -d "${TMPDIR:-/tmp}/calcvault-va-native.XXXXXX")"
trap 'rm -rf "${WORK}"' EXIT
cp -R "${JNI_SRC}/." "${WORK}/"

(
    cd "${WORK}"
    "${NDK}/ndk-build" \
        NDK_PROJECT_PATH=. \
        APP_BUILD_SCRIPT=Android.mk \
        NDK_APPLICATION_MK=Application.mk \
        -j"$(getconf _NPROCESSORS_ONLN 2>/dev/null || echo 4)"
)

for abi in "${ABIS[@]}"; do
    # ndk-build writes the stripped, deployable library to libs/<abi>; obj/local keeps debug info.
    src="${WORK}/libs/${abi}/libva++.so"
    dst="${OUT_DIR}/${abi}/libva++.so"
    if [[ ! -f "${src}" ]]; then
        echo "error: expected build output not found: ${src}" >&2
        exit 1
    fi
    mkdir -p "${OUT_DIR}/${abi}"
    cp "${src}" "${dst}.tmp"
    mv "${dst}.tmp" "${dst}"
    echo "==> Wrote ${dst}"
done

echo "==> Done. Checksums:"
sha256sum "${OUT_DIR}"/*/libva++.so
