# CalcVault v1.0.0

First public release: a Material You calculator with a hidden, encrypted, fully offline vault.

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

On first launch, create a 4–8 digit PIN (not starting with 0). **There is no PIN recovery** — if
you forget it, the vault cannot be decrypted. Later, the app opens as a calculator; type the PIN
and press `=` to reach the vault.

## Verification

| | |
|---|---|
| Package | `io.github.maltsoup.calcvault` |
| Version | `1.0.0` (versionCode 1) |
| Min / target SDK | 26 / 35 |
| APK size | 1,284,865 bytes (1.23 MB) |
| APK SHA-256 | `736b12349cf99f6cac965b9204a21c3eeeb346366599e77301ff7a38e14183ef` |
| Signer certificate SHA-256 | `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427` |
| Signer | `CN=CalcVault, OU=Open Source, O=CalcVault, L=Internet, ST=Internet, C=US` (RSA 4096; APK Signature Scheme v2) |
| Permissions | No runtime permissions; no `INTERNET`; merged manifest contains only AndroidX's auto-generated signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` |

- Automated checks: 19/19 JVM unit tests pass (expression engine, PIN throttle, calculator helpers);
  R8-minified release build; verified with `apksigner`.
- **Not tested on a physical device or emulator** in the build environment (none available). The
  app was verified by compilation, unit tests, static review and APK inspection — please report
  device-specific issues via GitHub Issues.

## Known limitations in 1.0.0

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
