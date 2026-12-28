# Releasing CalcVault

Release APKs are built locally with a private keystore that is **never committed**. The release
workflow here uses the project key (certificate SHA-256
`0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427`); whoever holds the matching
keystore is the only one who can publish updates for existing installs.

## One-time setup

Requirements: JDK 17+ (includes `keytool`), Android SDK with platform 35 and build-tools 35.0.0.

```bash
# From the repository root
./scripts/generate-keystore.sh
```

This creates:

- `keystore/calcvault-release.jks` — back this up safely; you need it for every future update
- `keystore.properties` — random passwords referenced by `app/build.gradle.kts`

Both paths are git-ignored (see `.gitignore`). Never commit, paste or upload them.

A ready-to-use workflow template lives in `ci/android.yml`: it runs unit tests and builds a debug
APK. It is kept outside `.github/workflows/` because the token used for the first release lacked
GitHub's `workflow` scope; copy it into `.github/workflows/android.yml` from an account or token
with that scope to activate CI. CI does not sign releases. If you want CI-signed releases later,
store the keystore as base64 in an encrypted secret and fail the workflow when it is absent.

## Build a signed release

```bash
./gradlew clean testDebugUnitTest assembleRelease
```

The signed APK is written to `app/build/outputs/apk/release/app-release.apk`. Since v1.1.0 it is
intentionally **not** minified/shrunk (see `app/build.gradle.kts`): VirtualApp resolves framework
classes, manifest stubs and native hooks by name at runtime, so R8 obfuscation/shrinking must stay
off. Native engine libraries are checked in; no NDK is needed for the Gradle build (only for
`./scripts/build-virtualapp-native.sh`).

Verify it:

```bash
BT="$ANDROID_HOME/build-tools/35.0.0"
"$BT/apksigner" verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
"$BT/aapt2" dump badging app/build/outputs/apk/release/app-release.apk | grep -E '^(package|minSdkVersion|targetSdkVersion|uses-permission)'
"$BT/aapt2" dump permissions app/build/outputs/apk/release/app-release.apk
sha256sum app/build/outputs/apk/release/app-release.apk
```

Expected:

- `apksigner` reports `Verifies` with `CN=CalcVault, OU=Open Source, O=CalcVault, ...` and one signer.
- Manifest permissions are exactly: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`,
  `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `REORDER_TASKS` (added in
  v1.1.5, a normal install-time permission so the engine can bring an existing cloned-app task to
  the front on Android 16), plus the AndroidX-generated signature-level
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. No dangerous runtime permissions.
- `<queries>` contains `MAIN`/`LAUNCHER` and `MAIN`/`HOME` intent entries (for cloning phone apps
  and listing installed home launchers; no `QUERY_ALL_PACKAGES`).
- `allowBackup=false`, `fullBackupContent=false`, `usesCleartextTraffic=true` (needed so cloned
  apps’ plain HTTP still works; vault/calculator code has no network I/O), and `largeHeap=true`
  (since v1.1.4, so cloned apps requesting a large heap get the larger ceiling in CalcVault's stub
  processes; a manifest flag, not a permission).
- `me.weishu.exposed.LogcatService` is absent (removed with `tools:node="remove"`).
- Exported components besides `MainActivity`: only engine job services protected by
  `android.permission.BIND_JOB_SERVICE` (`StubJob`, `DaemonJobService`) and AndroidX’s
  `ProfileInstallReceiver` protected by `android.permission.DUMP`. The engine stub activities
  (`ShortcutHandleActivity`, `ChooserActivity`, `ResolverActivity`) are forced to
  `exported=false` with `tools:replace="android:exported"`; `FileProvider` and the engine
  `BinderProvider` are `exported=false`.
- Native libs present: `lib/<abi>/libva++.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64`; every
  4 KB-aligned `LOAD` segment in `libva++.so` uses `0x4000` alignment for 16 KB page devices.
- Merged manifest should not contain a `PreviewActivity` (debug-only) or any permission/feature
  entries from the engine’s original library manifest.

## Publish a GitHub release

1. Bump `versionCode` / `versionName` in `app/build.gradle.kts`.
2. For changes under `virtualapp/src/main/jni`, rebuild `libva++.so` with
   `./scripts/build-virtualapp-native.sh` (NDK r27, 16 KB page alignment) and commit the updated
   binaries alongside the source.
3. Write the release notes (use `RELEASE_NOTES.md` as the template) and include the APK SHA-256,
   size, permissions and signer certificate SHA-256. Be explicit about what was *not* tested on a
   device (this project's build environment avoids emulators because of low RAM and has no physical
   device attached).
4. Create the tag and release, attaching the APK and checksums:

   ```bash
   APK=app/build/outputs/apk/release/app-release.apk
   cp "$APK" /tmp/app-release.apk
   (cd /tmp && sha256sum app-release.apk > SHA256SUMS.txt)

   git tag -a vX.Y.Z -m "CalcVault vX.Y.Z"
   git push origin main vX.Y.Z

   gh release create vX.Y.Z /tmp/app-release.apk /tmp/SHA256SUMS.txt \
     --title "CalcVault vX.Y.Z" --notes-file RELEASE_NOTES.md
   ```

   Without the `gh` CLI, use the GitHub REST API:
   `POST /repos/maltsoup/calcvault/releases` then
   `POST https://uploads.github.com/repos/maltsoup/calcvault/releases/<id>/assets?name=...`
   with `Authorization: Bearer <token>`.

5. Download the published assets from the release page and verify the published hash and
   `apksigner` output before announcing.
6. Keep `virtualapp/LICENSE-APACHE-2.0`, `virtualapp/README.md` and `NOTICE` in sync whenever the
   engine snapshot or local patches change.

## Key hygiene

- Keep `keystore/` and `keystore.properties` out of git, issues, screenshots and chats.
- If the key is lost or compromised, existing installs cannot be updated in place; publish a new
  application ID or clearly warn users to reinstall (which wipes the vault).
- Never upload the original bundled keystore from any other app, and never ship raw vault data.
