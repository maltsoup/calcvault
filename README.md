# CalcVault

A working **Material You calculator** with a hidden, encrypted vault for photos, videos and files —
plus an **experimental virtual space** for cloning and running other Android apps inside CalcVault.

CalcVault is an original, open-source Android app written in Kotlin with Jetpack Compose and Material 3.
It is designed to look and feel like a modern calculator app; type your PIN and press `=` to open the
private vault behind it. Vault contents stay on your device and are encrypted at rest. There are no
accounts, no ads, no analytics and no tracking.

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/maltsoup/calcvault)](https://github.com/maltsoup/calcvault/releases/latest)

> **Download:** grab the signed APK from [GitHub Releases](https://github.com/maltsoup/calcvault/releases/latest).
> Requires Android 8.0+ (API 26). There is no Play Store listing.

---

## What it does

### Calculator (the disguise)
- Google-Calculator-style UI built from scratch with Material You: dynamic wallpaper colors on
  Android 12+, custom Material palette on older versions, light/dark/system theme override.
- Expression engine with correct precedence, parentheses (auto-closed), unary minus, implicit
  multiplication (`2π`, `2(3+4)`), powers (`^`), factorial (`!`), calculator-style percentages
  (`100+10% = 110`), and scientific functions (`sin cos tan asin acos atan ln log √ abs`).
- `DEG`/`RAD` toggle, live preview while typing, expandable scientific strip, history sheet
  (tap an entry to reuse it), haptic key feedback, smart backspace, auto-scaling results.
- Adaptive launcher icon with a monochrome layer for themed icons; the launcher label is `Calculator`.

### Vault (unlocked by PIN + `=`)
- **Photos**: encrypted grid of thumbnails, zoomable full-screen viewer (pinch/double-tap).
- **Videos**: encrypted grid with thumbnails and duration, in-app player.
- **Files**: encrypted list; open documents in another app via a temporary FileProvider copy.
- **Settings**: change PIN, lock now, theme mode, storage statistics, app info.
- **Locking**: back button, lock icon, or leaving the app (except while a system picker or an
  external viewer is open) locks immediately and wipes the key from memory.

### Virtual space (experimental, Apps tab)
- **Clone apps from the phone** — lists launchable apps and copies the chosen app (base APK and
  split APKs, preserving split names) into a private copy inside CalcVault. Tapping an app that is
  already cloned updates the virtual copy from the phone.
- **Install an APK file** — the “Install APK” button opens the system file picker and installs a
  standalone APK into the virtual space. (Split-APK bundles picked as a single file are not
  supported; clone those from the phone instead.)
- **Run cloned apps** — tap a cloned app to launch it in the virtual space. Calculator goes to the
  background, so the vault **locks automatically**; returning to Calculator requires the PIN again.
- **Remove cloned apps** — the trash button deletes the virtual copy and its data inside the
  virtual space. The app installed on the phone and its data are not touched.
- **Engine** — powered by a patched fork of [VirtualApp](https://github.com/ISEKHON/VirtualApp)
  (based on asLody/VirtualApp; Xposed support disabled). Cloned apps run under CalcVault's UID
  with the engine remapping file paths, package lookups and Android components to per-clone data
  directories in CalcVault's private storage.

**Virtual space reality check (read before relying on it):**
- It is **experimental**. The upstream fork targets Android 5–14 and explicitly warns that it is
  unstable; hidden-API bypasses may stop working on Android 15/16, and the engine's foreground
  service is subject to newer Android background/foreground-service limits.
- Cloned apps are **not encrypted by the vault PIN**, and the sandbox is **not a hardened security
  boundary**. Treat it as compatibility tooling, not as protection against a hostile app.
- **No dangerous runtime permissions** (camera, microphone, location, contacts, storage, SMS…) are
  requested, so cloned apps that need them receive “denied” and may fail or show errors. The app
  also declares network permissions so cloned apps can access the internet; there is no per-app
  network blocking.
- Apps that rely on Google Play services / Play Integrity, signature checks, native anti-tamper,
  account managers, widgets, notification listeners or deep system integration often refuse to run
  or crash. Cleartext HTTP is permitted in the app so cloned apps that use plain HTTP keep working.
- Android may show a low-importance “Calculator background service” notification while the virtual
  space engine is running. Cloned apps appear in recents as their own tasks.
- Virtual space data lives in CalcVault's private storage and is removed when CalcVault is
  uninstalled or its storage is cleared.

### Privacy & permissions
- **Vault files are encrypted on device** with AES-256-GCM; the master key is wrapped by a
  PBKDF2-derived key and a device-bound Android Keystore RSA key (details below).
- **No tracking, ads, analytics, crash reporting or accounts.** The calculator and vault code
  perform no network I/O.
- **Manifest permissions** (needed only by the virtual space engine and apps cloned into it):
  - `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` — cloned apps run under CalcVault's
    UID and inherit its permissions, so network-using clones only work if the host declares these.
  - `WAKE_LOCK` — lets cloned apps hold wake locks through the engine.
  - `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` — the engine keeps its `:x` helper
    process in the foreground while hosting cloned apps.
  - AndroidX adds the signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.
  There are **no dangerous runtime permissions** and no runtime permission prompts.
- **Package visibility**: a `<queries>` entry for launcher intents lets the clone picker list
  launchable apps; `QUERY_ALL_PACKAGES` is not requested.
- Backups and device transfer are disabled; vault data and cloned-app data never leave the app's
  private storage except as described below.
- System photo picker and Storage Access Framework are used for adding/opening vault content and
  picking APK files, so storage permissions are never requested.
- **What leaves the app:** files you explicitly open in another app (via a temporary read-only
  `FileProvider` URI), the APK file you choose to install into the virtual space, and whatever
  cloned apps themselves send over the network.

---

## Install

1. Download `app-release.apk` and `SHA256SUMS.txt` from the
   [latest release](https://github.com/maltsoup/calcvault/releases/latest).
2. Verify the download:
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```
3. Allow installing unknown apps for your file manager/browser when prompted and install the APK.
4. Optional: check the signing certificate matches the one listed in the release notes
   (`apksigner verify --print-certs app-release.apk`).

Future updates must be signed with the same key; if you obtain the APK from anywhere other than
this repository's Releases, verify the hash and signer.

---

## How to use

1. **First launch** — create a 4–8 digit PIN (not starting with 0). It is entered twice. The vault
   opens immediately after setup.
2. **Later** — the app opens as a normal calculator. Type your PIN and press `=`.
3. **Locking** — press the lock icon in the top bar, press Back in the vault, or leave the app
   (including launching a cloned app). The next time Calculator is shown, it is locked.
4. **Wrong PIN** — after 5 wrong PINs the keypad refuses PIN attempts for 30 seconds (persisted
   across restarts). Other calculations still work.
5. **Virtual space** — open the vault, switch to the **Apps** tab, tap an app from the phone list
   to clone it (or **Install APK** to pick an APK file), then tap the cloned app to launch it.
   Use the trash icon on a cloned app to remove its virtual copy and data.

> **PIN rule on the calculator:** while the vault is locked, pressing `=` on a *bare 4–8 digit
> number* is a PIN attempt. That is the unlock gesture, so a plain 4–8 digit number cannot be
> evaluated directly — add an operator to make it an expression, e.g. `1234+0` or `600×2`.
> Numbers shorter than 4 digits and longer than 8 digits calculate normally, as does any
> expression. While the vault is unlocked the calculator is not shown.

**PIN lost = vault data lost** (cloned-app data in the virtual space can still be removed by
uninstalling CalcVault). There is no recovery question, email reset or backdoor.

---

## Security model

```
PIN ──PBKDF2-HMAC-SHA256 (120,000 iterations, 16-byte random salt)──▶ KEK (AES-256)
master key (random 256-bit) ──AES-256-GCM (KEK, AAD "calcvault:master:v1")──▶ PIN-wrapped blob
PIN-wrapped blob ──RSA-2048 OAEP-SHA256 with Android Keystore key (non-exportable, device-bound)──▶ files/vault/pin.json
```

- **Unlock requires both** the correct PIN (GCM authentication tag) and this device's Android
  Keystore key. `pin.json` alone (e.g. copied off a rooted device) is not enough to brute-force
  offline, because the RSA private key cannot be exported from the Keystore.
- **Changing the PIN** re-wraps the same random master key; existing files are not re-encrypted and
  stay readable.
- **Every vault file** (photo, video, file, thumbnail, index) is encrypted separately with
  AES-256-GCM using a fresh random 96-bit IV. On-disk blob format:
  `"CVF\x01"` magic + 12-byte IV + ciphertext + 128-bit tag. File names, MIME types, sizes and
  timestamps exist only inside the encrypted index (`index.enc`).
- **Memory**: the master key is kept only while unlocked. Key use is reference-counted, so locking
  during an import finishes that I/O consistently and zeroes the key as soon as it is released.
  Pending unlocks are invalidated by a lifecycle epoch when the app goes to the background.
- **Screen protection**: `FLAG_SECURE` is enabled while the vault is open (blocks screenshots,
  screen recording and blank recents thumbnails). The calculator facade stays normal. Cloned apps
  run in their own activities and follow their own screen-protection settings.
- **Temp files**: decrypted copies are written only to `cacheDir/vault_tmp/`, exposed read-only to
  one chosen viewer via `FileProvider`, and deleted on lock. APKs picked for installation are
  copied into `cacheDir/virtual_import/` and deleted after installation. Some player/cache copies
  may be held by the receiving app — that app already has the content you chose to open.
- **Lockout**: 5 consecutive wrong PINs trigger a persisted 30-second cooldown. Rate limiting is
  enforced by the app UI; PBKDF2 already makes each guess deliberately slow (~120k iterations).
- **No backups**: `allowBackup=false`, `fullBackupContent=false` and data-extraction rules exclude
  everything. Uninstalling or clearing app data permanently destroys the vault and virtual space.
- **Exported components**: only `MainActivity` is exported without a permission (it is the
  launcher entry). Engine stub activities (`ShortcutHandleActivity`, `ChooserActivity`,
  `ResolverActivity`) are forced to `exported=false`, the engine's `LogcatService` is removed, and
  only job services guarded by `BIND_JOB_SERVICE` plus AndroidX's `DUMP`-protected
  `ProfileInstallReceiver` remain exported.
- **Virtual space is outside the vault encryption boundary.** The PIN protects vault items in
  Photos/Videos/Files. Cloned-app APKs and their data are stored unencrypted in CalcVault's
  private app storage (protected by normal Android app sandboxing, not by the vault PIN). The
  engine runs cloned apps in the same Linux UID as CalcVault, and the virtual space should not be
  treated as a secure sandbox for untrusted or malicious apps.

### Honest limitations (read this)
- **The virtual space is experimental and unverified on real hardware by this build.** No device
  or emulator run was performed for v1.1.0 (emulators were intentionally avoided because of low
  RAM, and no physical device is attached), so the engine's runtime behaviour (cloning, launching,
  split APKs, hidden-API bypass on Android 15/16, foreground service limits) has not been exercised
  end-to-end. Verification was: compilation, 24 passing JVM unit tests (expression engine, PIN
  lockout, calculator helpers, vault crypto), a release build, merged-manifest inspection,
  `zipalign` and `apksigner` verification. Please report device results via GitHub Issues.
- **Not a system-level app hider.** Cloning an app does not hide or uninstall the copy on your
  phone, does not hide CalcVault itself beyond its `Calculator` label/icon, and does not stop
  Android recents or notifications from showing cloned apps. The original app on the phone stays
  installed and visible.
- **Cloned apps may fail.** Engine limitations include: no dangerous runtime permissions granted
  (camera, microphone, location, contacts, storage, etc.), no per-app network blocking, no GMS
  installation, fake/fallback signatures on some Android versions, SELinux denials, scoped-storage
  quirks, and Android 15+ foreground-service restrictions. Apps with root/emulator/tamper checks
  or Play Integrity requirements will usually refuse to run.
- **PIN only** — no biometrics, no duress PIN, no secure export/backup. A forgotten PIN cannot be
  recovered.
- **Flash storage** does not guarantee physical erasure of deleted ciphertext or deleted virtual
  app data; deleting an item removes its blobs and index entry.
- **Device security matters.** Rooted, compromised, debug-build or malware-infected devices can
  observe memory or input while the vault is unlocked. The threat model for the vault is a casual
  snooper plus at-rest theft of app data files.
- **JVM zeroization is best-effort.** Byte arrays are wiped in `finally` blocks, but the JVM may
  have made internal copies. No claim of formal memory-erasure guarantees is made.
- **External apps**: opening a vault file shares a temporary read-only URI with the app you
  choose; exporting/editing is that app's responsibility.
- **Network access**: the app declares `INTERNET` for cloned apps. The calculator and vault do not
  contain networking code, but the permission is present in the manifest and cloned apps can use
  it (including plain HTTP) under CalcVault's UID.

See [SECURITY.md](SECURITY.md) for reporting and [PRIVACY.md](PRIVACY.md) for the privacy summary.

---

## Build from source

Requirements: JDK 17+, Android SDK with platform `android-35` and build-tools `35.0.0`.
Gradle 8.11.1 is provided by the wrapper. The NDK is **not** needed for a normal build because
the VirtualApp engine's native library (`libva++.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64`) is
checked in under `virtualapp/src/main/jniLibs/`; NDK r27 (`27.3.13750724`) is only required to
rebuild it from `virtualapp/src/main/jni/` via `./scripts/build-virtualapp-native.sh`.

```bash
git clone https://github.com/maltsoup/calcvault.git
cd calcvault
echo "sdk.dir=$ANDROID_HOME" > local.properties   # or point at your SDK
./gradlew testDebugUnitTest assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

The build resolves a few legacy Xposed/relinker artifacts from the Aliyun public mirror
(`https://maven.aliyun.com/repository/public`) because they are no longer on Maven Central or
JCenter; repository content filtering in `settings.gradle.kts` restricts that mirror to those
groups only.

A CI workflow template is included at [`ci/android.yml`](ci/android.yml) (unit tests + debug APK
artifact). It is not active yet because the token used to publish releases lacks GitHub's
`workflow` scope; copy it to `.github/workflows/android.yml` to enable it.

### Signed release build

```bash
./scripts/generate-keystore.sh          # creates keystore/ + keystore.properties (both git-ignored)
./gradlew clean testDebugUnitTest assembleRelease
```

Release APK: `app/build/outputs/apk/release/app-release.apk`. Since v1.1.0 the release build is
intentionally **not** minified/shrunk (R8/obfuscation can break VirtualApp's reflection and
manifest-stub lookups); the APK is larger than v1.0.x as a result.
Full steps and verification commands are in [RELEASING.md](RELEASING.md).

### Tech stack

| Piece | Choice |
|---|---|
| Language | Kotlin 2.0.21, Java 17 target |
| UI | Jetpack Compose (BOM 2024.12.01), Material 3, dynamic color |
| Build | Android Gradle Plugin 8.7.3, Gradle 8.11.1 |
| SDK | compile/target 35, min 26 (Android 8.0) |
| Crypto | JCA (`AES/GCM/NoPadding`, `PBKDF2WithHmacSHA256`, `RSA/ECB/OAEPWithSHA-256AndMGF1Padding`) + Android Keystore |
| Virtual space | Patched [ISEKHON/VirtualApp](https://github.com/ISEKHON/VirtualApp) fork as `:virtualapp` module; prebuilt native hooks built with NDK r27, 16 KB page alignment |
| Tests | JUnit 4 JVM unit tests |

### Project layout

```
app/src/main/java/io/github/maltsoup/calcvault/
  MainActivity.kt              # FLAG_SECURE + auto-lock lifecycle
  CalcVaultApplication.kt      # starts VirtualCore in every process; holds the repository
  calc/CalculatorEngine.kt     # tokenizer → parser → evaluator + formatter (pure Kotlin)
  vault/VaultCrypto.kt         # PIN/Keystore key wrapping + streaming AES-GCM
  vault/VaultRepository.kt     # session, encrypted index, import/thumbnails/temp files
  vault/PinThrottle.kt         # pure brute-force throttle
  virtual/VirtualSpace.kt      # clone/install/list/launch/remove + guest icon/label loading
  ui/CalculatorScreen.kt       # calculator facade, PIN setup, history
  ui/vault/VaultScreen.kt      # tabs, pickers, grids, file list
  ui/vault/VirtualSpaceTab.kt  # Apps tab UI + controller
  ui/vault/Viewers.kt          # encrypted photo viewer + video player
  ui/vault/SettingsTab.kt      # settings, change PIN, stats
  ui/theme/Theme.kt            # Material You + fallback palette
app/src/test/java/...          # engine, throttle and helper tests
virtualapp/                    # patched VirtualApp library module (see its README.md)
scripts/                       # keystore generator, VirtualApp native rebuild script
```

---

## Third-party components and license

CalcVault is licensed under the [Apache License 2.0](LICENSE). It bundles and links third-party
open-source software; see [NOTICE](NOTICE) for full attribution and license notes (including the
LGPL-3.0 Substrate components in `virtualapp/licenses/LGPL-3.0.txt`):

- **VirtualApp** — patched fork of [ISEKHON/VirtualApp](https://github.com/ISEKHON/VirtualApp)
  (itself based on [asLody/VirtualApp](https://github.com/asLody/VirtualApp)), distributed by the
  fork under Apache-2.0; license copy in `virtualapp/LICENSE-APACHE-2.0`, provenance and local
  changes in `virtualapp/README.md`. The original asLody repository has no `LICENSE` file, so its
  upstream licensing is historically ambiguous.
- **Native engine components in `libva++.so`** — Cydia Substrate hook code (Jay Freeman / saurik,
  LGPL-3.0-or-later; source in `virtualapp/src/main/jni/Substrate`, license copy in
  `virtualapp/licenses/LGPL-3.0.txt`), And64InlineHook and fake_dlfcn (MIT), fbjni (bundled source
  headers declare a BSD-style license; upstream is now Apache-2.0), and Hacker Disassembler Engine
  64 (copyright notice in source).
- AndroidX / Jetpack Compose, Kotlin, kotlinx.coroutines (Apache-2.0).
- Engine Maven dependencies: `me.weishu:epic` (Apache-2.0), `me.weishu:free_reflection` (MIT),
  `org.lsposed.hiddenapibypass` (Apache-2.0), `com.getkeepsafe.relinker` (Apache-2.0), and
  `me.weishu.exposed:exposed-core` / `exposed-xposedapi` from `android-hacker/exposed` (no LICENSE
  file in that repository; the related VirtualXposed project is GPL-3.0; Xposed module loading is
  disabled in CalcVault, but the artifacts remain linked).
- No endorsement by any of the above projects or authors is implied.

## Roadmap

- More runtime verification of the virtual space on real devices (Android 13–16) and bug fixes.
- Optional per-clone permission prompts and hardware-permission support.
- Optional biometric unlock (Keystore user-auth-bound key).
- Encrypted vault backup/export and import.
- PIN change hardening / duress PIN / custom keypad themes.

---

## Disclaimer

CalcVault is an independent open-source project. It is **not affiliated with, endorsed by, or
sponsored by Google LLC**, asLody/ISEKHON, or the makers of “Calculator Vault – App Hider” or any
similar app. “Google”, “Google Calculator” and “Android” are trademarks of Google LLC. All
CalcVault code, resources, icons, branding and signing keys in this repository are original to
this project; no third-party app binaries or assets are redistributed beyond the open-source
VirtualApp engine sources and libraries listed above.

## License

[Apache License 2.0](LICENSE) © CalcVault contributors. Third-party attributions are listed in
[NOTICE](NOTICE).
