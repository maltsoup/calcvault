# CalcVault

A working **Material You calculator** with a hidden, encrypted vault for photos, videos and files.

CalcVault is an original, open-source Android app written in Kotlin with Jetpack Compose and Material 3.
It is designed to look and feel like a modern calculator app; type your PIN and press `=` to open the
private vault behind it. Everything stays on your device: no accounts, no ads, no analytics, no network.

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

### Privacy by design
- **Zero runtime permissions.** No internet permission at all — the app cannot phone home or
  download anything. (The merged manifest contains only the signature-level
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` that AndroidX generates automatically.)
- **No tracking, ads, analytics, crash reporting or third-party SDKs.** Only AndroidX/Kotlin/Compose.
- Backups and device transfer are disabled; vault data never leaves the app's private storage.
- System photo picker and Storage Access Framework are used for adding/opening content, so the app
  never requests storage permissions.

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
3. **Locking** — press the lock icon in the top bar, press Back in the vault, or leave the app.
   The next launch shows the calculator again.
4. **Wrong PIN** — after 5 wrong PINs the keypad refuses PIN attempts for 30 seconds (persisted
   across restarts). Other calculations still work.

> **PIN rule on the calculator:** while the vault is locked, pressing `=` on a *bare 4–8 digit
> number* is a PIN attempt. That is the unlock gesture, so a plain 4–8 digit number cannot be
> evaluated directly — add an operator to make it an expression, e.g. `1234+0` or `600×2`.
> Numbers shorter than 4 digits and longer than 8 digits calculate normally, as does any
> expression. While the vault is unlocked the calculator is not shown.

**PIN lost = data lost.** There is no recovery question, email reset or backdoor.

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
- **Every file** (photo, video, file, thumbnail, index) is encrypted separately with AES-256-GCM
  using a fresh random 96-bit IV. On-disk blob format:
  `"CVF\x01"` magic + 12-byte IV + ciphertext + 128-bit tag. File names, MIME types, sizes and
  timestamps exist only inside the encrypted index (`index.enc`).
- **Memory**: the master key is kept only while unlocked. Key use is reference-counted, so locking
  during an import finishes that I/O consistently and zeroes the key as soon as it is released.
  Pending unlocks are invalidated by a lifecycle epoch when the app goes to the background.
- **Screen protection**: `FLAG_SECURE` is enabled while the vault is open (blocks screenshots,
  screen recording and blank recents thumbnails). The calculator facade stays normal.
- **Temp files**: decrypted copies are written only to `cacheDir/vault_tmp/`, exposed read-only to
  one chosen viewer via `FileProvider`, and deleted on lock. Some player/cache copies may be held
  by the receiving app — that app already has the content you chose to open.
- **Lockout**: 5 consecutive wrong PINs trigger a persisted 30-second cooldown. Rate limiting is
  enforced by the app UI; PBKDF2 already makes each guess deliberately slow (~120k iterations).
- **No backups**: `allowBackup=false`, `fullBackupContent=false` and data-extraction rules exclude
  everything. Uninstalling or clearing app data permanently destroys the vault.

### Honest limitations (read this)
- **Not an app hider, launcher, or virtual sandbox.** This v1 does not hide other apps, run a
  VirtualApp-style container, or include a private browser. The description of the style of app
  that inspired this project is not a claim of feature parity.
- **No on-device run was performed by the build environment** (no emulator/device available there).
  Verification is: 24 passing JVM unit tests (expression engine, PIN lockout, calculator helpers,
  vault crypto), successful R8 release build, and `apksigner` verification. Please report anything
  that misbehaves on real hardware via GitHub Issues.
- **PIN only** — no biometrics, no duress PIN, no secure export/backup in v1. A forgotten PIN
  cannot be recovered.
- **Flash storage** does not guarantee physical erasure of deleted ciphertext; deleting an item
  removes its blobs and index entry.
- **Device security matters.** Rooted, compromised, debug-build or malware-infected devices can
  observe memory or input while the vault is unlocked. The threat model is a casual snooper plus
  at-rest theft of app data files.
- **JVM zeroization is best-effort.** Byte arrays are wiped in `finally` blocks, but the JVM may
  have made internal copies. No claim of formal memory-erasure guarantees is made.
- **External apps**: opening a file shares a temporary read-only URI with the app you choose;
  exporting/editing is that app's responsibility.

See [SECURITY.md](SECURITY.md) for reporting and [PRIVACY.md](PRIVACY.md) for the privacy summary.

---

## Build from source

Requirements: JDK 17+, Android SDK with platform `android-35` and build-tools `35.0.0`.
Gradle 8.11.1 is provided by the wrapper.

```bash
git clone https://github.com/maltsoup/calcvault.git
cd calcvault
echo "sdk.dir=$ANDROID_HOME" > local.properties   # or point at your SDK
./gradlew testDebugUnitTest assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

A CI workflow template is included at [`ci/android.yml`](ci/android.yml) (unit tests + debug APK
artifact). It is not active yet because the token used to publish this initial release lacked
GitHub's `workflow` scope; copy it to `.github/workflows/android.yml` to enable it.

### Signed release build

```bash
./scripts/generate-keystore.sh          # creates keystore/ + keystore.properties (both git-ignored)
./gradlew clean testDebugUnitTest assembleRelease
```

Release APK: `app/build/outputs/apk/release/app-release.apk` (R8 minified, resources shrunk).
Full steps and verification commands are in [RELEASING.md](RELEASING.md).

### Tech stack

| Piece | Choice |
|---|---|
| Language | Kotlin 2.0.21, Java 17 target |
| UI | Jetpack Compose (BOM 2024.12.01), Material 3, dynamic color |
| Build | Android Gradle Plugin 8.7.3, Gradle 8.11.1 |
| SDK | compile/target 35, min 26 (Android 8.0) |
| Crypto | JCA (`AES/GCM/NoPadding`, `PBKDF2WithHmacSHA256`, `RSA/ECB/OAEPWithSHA-256AndMGF1Padding`) + Android Keystore |
| Tests | JUnit 4 JVM unit tests |

### Project layout

```
app/src/main/java/io/github/maltsoup/calcvault/
  MainActivity.kt              # FLAG_SECURE + auto-lock lifecycle
  CalcVaultApplication.kt      # holds the repository
  calc/CalculatorEngine.kt     # tokenizer → parser → evaluator + formatter (pure Kotlin)
  vault/VaultCrypto.kt         # PIN/Keystore key wrapping + streaming AES-GCM
  vault/VaultRepository.kt     # session, encrypted index, import/thumbnails/temp files
  vault/PinThrottle.kt         # pure brute-force throttle
  ui/CalculatorScreen.kt       # calculator facade, PIN setup, history
  ui/vault/VaultScreen.kt      # tabs, pickers, grids, file list
  ui/vault/Viewers.kt          # encrypted photo viewer + video player
  ui/vault/SettingsTab.kt      # settings, change PIN, stats
  ui/theme/Theme.kt            # Material You + fallback palette
app/src/test/java/...          # engine, throttle and helper tests
```

---

## Roadmap (not in v1)

- Optional biometric unlock (Keystore user-auth-bound key).
- Encrypted vault backup/export and import.
- PIN change hardening / duress PIN / custom keypad themes.
- Optional disguise presets and (only with a realistic security design) launcher-level hiding.

---

## Disclaimer

CalcVault is an independent open-source project. It is **not affiliated with, endorsed by, or
sponsored by Google LLC** or by the makers of “Calculator Vault – App Hider” or any similar app.
“Google”, “Google Calculator” and “Android” are trademarks of Google LLC. All code, resources,
icons, branding and signing keys in this repository are original to this project; no third-party
app binaries, code or assets are included or redistributed.

## License

[Apache License 2.0](LICENSE) © CalcVault contributors.
