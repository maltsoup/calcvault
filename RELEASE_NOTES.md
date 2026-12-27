# CalcVault v1.0.1

First **working** public release: a Material You calculator with a hidden, encrypted, fully offline vault.

> **Fixes v1.0.0, which could not create a PIN.** Please install v1.0.1 instead of v1.0.0.

## Fixes in 1.0.1 (important)

- **PIN setup failed every time on 1.0.0** (`Could not create the vault. Please try again.`). The
  app tried to create its RSA Android Keystore key with `KeyGenerator.getInstance("RSA",
  "AndroidKeyStore")`, but Android KeyStore only registers RSA key generation through
  `KeyPairGenerator`. The exception was swallowed, so every PIN attempt failed. It now uses
  `KeyPairGenerator` with a 2048-bit RSA OAEP key.
- **PBKDF2 key was zeroed before use.** `deriveKek` wiped the derived key array in a `finally`
  block even though it returned that same array, which would have turned every PIN's key-encryption
  key into 32 zero bytes (letting any valid-format PIN pass the GCM check). Removed the wipe from
  the derivation function; callers already wipe the key after use.
- Added `VaultCryptoTest` unit tests covering key derivation, PIN-dependence of the derived key,
  failure to decrypt with a wrong-PIN key, blob round-trip/tamper detection, and PIN rules.
- Added local-only `Log.w` diagnostics (logcat tag `CalcVault`) for unexpected Keystore failures.

**Upgrading from 1.0.0:** safe to install directly over it. v1.0.0 always failed before writing a
PIN, so there is no vault data to migrate. The signing key is unchanged.

## Highlights

- **Calculator facade** — expression parser with precedence, parentheses, implicit multiplication,
  powers, factorials, calculator-style percentages, scientific functions, `DEG`/`RAD`, live preview,
  history, haptics, adaptive + monochrome launcher icon, label `Calculator`.
- **Hidden vault** — while locked, type your PIN on the calculator and press `=` to unlock.
- **Encrypted Photos, Videos and Files** — photo grid + zoomable viewer, video grid + in-app
  player, file list with "open with" via a temporary read-only FileProvider URI.
- **Material You** — dynamic wallpaper colors on Android 12+, built-in Material 3 palette below,
  system/light/dark override in Settings.
- **Security** — random 256-bit master key wrapped by PBKDF2-HMAC-SHA256 (120,000 iterations) + a
  device-bound Android Keystore RSA-2048 OAEP key; every file, thumbnail and the index encrypted
  with AES-256-GCM; `FLAG_SECURE` while unlocked; auto-lock on background; 5 wrong PINs →
  30 s persisted cooldown; backups disabled; no runtime permissions, no internet permission.
- **Settings** — change PIN, lock now, theme mode, encrypted storage stats, about.

## Download & install

1. Download `app-release.apk` and `SHA256SUMS.txt` below.
2. Verify the checksum:
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```
3. Install the APK (allow installing unknown apps when prompted). Requires **Android 8.0+ (API 26)**.
4. If you installed v1.0.0, install this over it; Android will update it in place.

On first launch, create a 4–8 digit PIN (not starting with 0). **There is no PIN recovery** — if
you forget it, the vault cannot be decrypted. Later, the app opens as a calculator; type the PIN
and press `=` to reach the vault.

## Verification

| | |
|---|---|
| Package | `io.github.maltsoup.calcvault` |
| Version | `1.0.1` (versionCode 2) |
| Min / target SDK | 26 / 35 |
| APK size | 1,284,865 bytes (1.23 MB) |
| APK SHA-256 | `183e5c644a5d91564a6db88d1c6ee74ccd25ed34591c9871484155d2b9e36481` |
| Signer certificate SHA-256 | `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427` |
| Signer | `CN=CalcVault, OU=Open Source, O=CalcVault, L=Internet, ST=Internet, C=US` (RSA 4096; APK Signature Scheme v2) |
| Permissions | No runtime permissions; no `INTERNET`; merged manifest contains only AndroidX's auto-generated signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` |

- Automated checks: 24/24 JVM unit tests pass (expression engine, PIN throttle, calculator helpers,
  vault crypto); R8-minified release build; verified with `apksigner`.
- **Not tested on a physical device or emulator by the build environment** (none available). The
  app was verified by compilation, unit tests, static review and APK inspection — please report
  device-specific issues via GitHub Issues.

## Known limitations in 1.0.x

- This is a calculator + PIN + encrypted vault. It **does not hide other apps**, has no launcher
  replacement, no VirtualApp-style sandbox and no built-in browser. Those are not included in v1.
- While locked, a bare 4–8 digit number followed by `=` is treated as a PIN attempt; add an operator
  (e.g. `1234+0`) to calculate with it.
- PIN only (no biometrics), no encrypted backup/export/import yet, and no PIN recovery.
- Deleted items are removed from the encrypted index and their blobs are deleted; flash storage does
  not guarantee forensic erasure of old blocks.
- Not affiliated with Google or with any “Calculator Vault” app; original code, assets, icon and
  signing key under Apache-2.0.

## License

Apache License 2.0 — see [LICENSE](https://github.com/maltsoup/calcvault/blob/main/LICENSE).
