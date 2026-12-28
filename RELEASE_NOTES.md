# CalcVault v1.1.4 — launcher-style Home, cloned-app crash diagnostics, large-heap flag

This release turns the vault's landing screen into an original Material You **launcher-style Home**
screen right after unlock, adds on-device **cloned-app crash diagnostics** so failures like the
reported Discord crash can finally be identified, and sets `android:largeHeap="true"` on the host
application as a compatibility mitigation for large cloned apps.

> **Reality check before installing.** v1.1.4 was built and checked locally with compilation, JVM
> unit tests, and APK/manifest/signature inspection only — **no device or emulator run was
> performed by the maintainer** (emulators were intentionally avoided due to low RAM and no device
> is attached). Real-device tests by the user confirmed that **Clock** clones and launches on
> v1.1.3, and that **Discord** clones, launches, shows its main screen, and then crashes. The
> Discord crash could not be reproduced locally and its root cause is **not confirmed**; static
> inspection of the Discord XAPK did not isolate a definite cause. v1.1.4's launcher-style Home,
> the crash dialog/Settings diagnostics UI, and the large-heap change have **not** been verified on
> a device by the maintainer, and `largeHeap` is a mitigation, not a confirmed Discord fix. If
> Discord still crashes, the app should now capture why — see
> [“If Discord or another cloned app still crashes”](#if-discord-or-another-cloned-app-still-crashes).

## User request for this release

The user asked for the vault to open directly to a launcher/home screen like the one they expected
from a calculator-vault app, with the Images and Videos vaults presented as apps on that home
screen, and for a way to diagnose why cloned Discord crashes after its main screen appears. The
home screen is implemented from scratch with original Compose layout, Material colors and Material
icons; no Google Calculator, AOSP Launcher3, reference-app assets or code are copied.

## What's new in v1.1.4

### Launcher-style Home immediately after unlock
- **Material You wallpaper and clock** — Home draws a soft vertical gradient from the current
  dynamic color scheme (Android 12+) or the built-in fallback palette (older Android), with a
  diagonal primary/tertiary glow, a large 64sp clock, live date, a circular lock button, and a
  “Vault unlocked · on this device only” pill. The clock updates every 15 seconds from device
  local time.
- **App grid** — a four-column grid with a **Cloned Apps** manager tile (badge showing the number
  of cloned apps) followed by one icon per cloned app (guest icon + label, dimmed overlay with a
  spinner while launching; tap to launch with the same controller guards as before). With no
  clones, a hint card opens the Cloned Apps manager (or explains that the virtual-space engine
  could not start). A short privacy note reminds the user that only vault items are encrypted by
  the PIN.
- **Vault apps in a dock** — a translucent rounded dock at the bottom holds **Images**, **Videos**,
  **Files** and **Settings** app icons, with count badges for images, videos and files. Tapping an
  icon opens that vault screen; the Cloned Apps tile opens the cloned-app manager.
- **No bottom navigation bar** — detail screens now have a top app bar with a back arrow (returns
  to Home) and the lock button. Back on a detail screen returns to Home; Back on Home locks the
  vault. The Home Scaffold is transparent with zero content insets; the snackbar host uses
  navigation-bar padding.
- **Wording** — the Photos vault is labelled **Images**, and the Apps manager is labelled
  **Cloned Apps** on Home and in its top bar. FAB labels are “Add images”, “Add videos”, “Add
  files” and “Install APK”. Empty-state and delete-dialog wording follows the same naming.
- **External launcher picker moved to Settings** — the card that lists launchers already installed
  on the phone (detected through the `HOME` intent, e.g. Lawnchair if installed separately) is now
  Settings-only, since the vault Home screen is itself a launcher-style home. CalcVault still does
  not bundle or copy any launcher; the optional **Get Lawnchair** button still opens its releases
  page in the browser.
- **Not a system Home replacement** — CalcVault does not declare a `HOME` intent-filter and cannot
  be chosen as the phone's default launcher. This is a launcher-*style* home inside the vault.

### Cloned-app crash diagnostics (local only)
- **Java crash capture in the engine** — new pure-Java `GuestCrashStore`
  (`virtualapp/.../helper/crash/GuestCrashStore.java`) stores bounded uncaught-exception reports
  (max 48K characters, newest 8 kept) in the host app's private
  `filesDir/guest-crashes/crash-<ms>-<random>.txt`. `VClientImpl`'s default uncaught-exception
  handler and `RootThreadGroup.uncaughtException` call `recordGuestCrash(t, e)` **before** the
  engine's existing crash handling. Each report includes time (epoch + UTC), guest package,
  guest process, thread, host stub process name (`:p0`, …), device manufacturer/model, Android
  API/release, ABIs, host CalcVault version, guest target SDK, guest base/split APK paths and
  native library dir, a sanitized context line or two, a `---` separator and the Java stack trace. `recordGuestCrash` is best-effort and never
  throws; retention pruning and header/line truncation keep the store small.
- **Android exit reasons (API 30+)** — host-side `ClonedAppDiagnostics` combines Java reports with
  `ActivityManager.getHistoricalProcessExitReasons` for CalcVault's own stub processes (`:p0`,
  `:p1`, …; the `:x` engine process is skipped). Failure reasons kept are `REASON_CRASH` (Java
  crash), `REASON_CRASH_NATIVE` (native crash, with status/signal and tombstone),
  `REASON_ANR` (not responding) and `REASON_INITIALIZATION_FAILURE`; normal exits, user stops, low
  memory kills and other reasons are not treated as crashes. Where Android provides a trace
  (native tombstone or ANR trace), at most 24KB is read; if none exists the report says so.
  Duplicate `REASON_CRASH` exit entries within 15 seconds of a captured Java crash for the same
  process are folded into the richer Java report.
- **Last-launch attribution** — before `VirtualSpace.launchApp`, the Cloned Apps controller writes
  the timestamp, package and label of the launched clone to `filesDir/cloned-app-last-launch.txt`.
  Java reports carry their own guest package; system exit reasons have no package name, so they
  are matched to the last launch approximately (5 seconds before through 24 hours after the
  launch). That attribution is intentionally documented as approximate, not definitive.
- **Unseen-crash dialog on unlock** — after unlocking, Home checks for the newest failure from the
  last launch that has not been dismissed or copied and shows a **“Cloned app stopped”** dialog
  with the app label/package, failure kind and time, headline, and a scrollable monospace report
  (detail headline plus full report). Buttons are **Copy details** (places the report on the
  clipboard) and **Dismiss**; either marks that timestamp seen via
  `cloned_app_diagnostics`/`seen_until_ms` in app-private SharedPreferences. The dialog is only
  shown once per unseen failure.
- **Settings → Cloned-app diagnostics** — a new section (before About) lists up to 5 recent
  failures (newest first), opens the same details dialog for any entry, and offers **Copy reports**
  (formats up to 5 entries, bounded to 64K characters) and **Clear** (deletes stored report files
  and resets the dismissed marker). A note explains that Java stack traces are only available for
  uncaught Java exceptions, while Android stops for native crashes/ANRs are listed only when the
  system records them.
- **Privacy** — reports never leave the device automatically and there is no crash-reporting SDK.
  They are stored unencrypted in CalcVault's private storage (outside the vault PIN boundary), are
  only copied to the clipboard when the user taps Copy, and can contain sensitive details (package
  names, paths, memory addresses, exception messages), so review before sharing. Clearing app
  data or uninstalling CalcVault removes them.

### Large-heap host flag
- **`android:largeHeap="true"`** is now set on CalcVault's `<application>`. Cloned apps run inside
  CalcVault's stub processes, so a guest that declares `largeHeap` (Discord's manifest does) only
  receives the larger heap ceiling if the host process has it. This raises the heap limit available
  to cloned apps; it does not reserve memory up front and is not a permission. It is a plausible
  compatibility mitigation for memory-heavy apps such as Discord on low-RAM devices, but it is
  **not confirmed** to fix the reported Discord crash.

### Tests
- **New `GuestCrashStoreTest`** (7 JVM tests): report format/headline, truncation to 48K chars,
  header sanitization and context lines, write/list ordering, retention pruning to 8 newest files,
  package filtering/latest lookup, and clear (including temp files).
- **New `ClonedAppFailuresTest`** (9 JVM tests): exit-reason labels/descriptions/failure
  classification, launch-window matching, Java-vs-exit dedupe and newest-first merge, unseen
  failure selection, time formatting, bounded report formatting, and last-launch encoding/decoding
  with sanitization.
- **Full suite: 65/65 JVM unit tests pass** (49 previous + 16 new).

## Permissions and manifest changes

- **No new Android permissions.** The permission set is unchanged: `INTERNET`,
  `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_DATA_SYNC` (plus AndroidX's signature-level
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`). No dangerous runtime permissions.
- `<queries>` is unchanged (`MAIN`/`LAUNCHER` and `MAIN`/`HOME`); `QUERY_ALL_PACKAGES` is still not
  requested. `usesCleartextTraffic="true"` is unchanged (only so cloned apps can use plain HTTP).
- **New manifest flag:** `android:largeHeap="true"` on `<application>`.
- `versionCode` is now **7** and `versionName` is **1.1.4**; label remains `Calculator`.
- No changes to vault encryption, PIN/lockout, `FLAG_SECURE`, auto-lock lifecycle, vault formats,
  clone installation/storage or the engine's native library (`libva++.so` is unchanged).

## Discord status

The user reported on v1.1.3 that Discord clones and launches, displays its main screen, and then
crashes. The maintainer has no device/emulator to reproduce it and no crash log from that run, so
**no specific Discord crash root cause has been confirmed or fixed** in v1.1.4. Static inspection
of the user's Discord 359.24 XAPK showed a split-APK app (base + config splits) targeting SDK 36,
with a custom `AppComponentFactory`, React Native/Hermes native libraries in the
`config.arm64_v8a` split, two `extractNativeLibs=false` Krisp feature-split APKs, and
`largeHeap=true`; the engine already copies base + split APKs read-only and extracts native
libraries from every APK, and all splits pass zipalign 16KB checks. That analysis alone did not
identify the crash, which is why v1.1.4 focuses on capturing the real failure and on the plausible
large-heap gap.

## If Discord or another cloned app still crashes

1. Install v1.1.4 over v1.1.3 (same signing key; vault and clones are kept).
2. Launch Discord again and wait for it to stop. Return to CalcVault and unlock with your PIN.
3. Home should show **“Cloned app stopped”** for the last launch. Tap **Copy details**.
   - If the dialog was already dismissed or does not appear, open **Settings → Cloned-app
     diagnostics**, tap the newest entry, or tap **Copy reports**.
   - Note: system exit reasons require Android 11+ (API 30+). Uncaught Java exceptions are
     captured by the engine on all supported versions (Android 8+). Native crashes or ANRs may
     show only the exit reason and signal if Android did not retain a tombstone/ANR trace.
4. Open a GitHub issue and paste the copied report (review it first — it can include paths and
   package names), along with:
   - phone model, Android version and OEM/ROM build;
   - the Discord package name/version you cloned and whether re-cloning changes anything;
   - what you saw (how long the main screen stayed up, any on-screen error or snackbar text);
   - if no diagnostic entry appears at all, `adb logcat` lines captured while launching, filtered
     for `CalcVault`, `TransactionHandlerProxy`, `TransactionHandlerStub`, `VClientImpl`,
     `VirtualActivityStack`, `VActivityManager`, `VirtualCore`, `PackageParserCompat`,
     `ClonedApkFiles`, `HiddenApiBypass`, `ActivityTaskManager`, `AndroidRuntime` and
     `TransactionExecutor`.

## Verification

| | |
|---|---|
| Package | `io.github.maltsoup.calcvault` |
| Version | `1.1.4` (versionCode 7) |
| Min / target SDK | 26 / 35 |
| Label | `Calculator` |
| APK size | 14,008,894 bytes (~13.36 MiB; minification/resource shrinking still disabled for VirtualApp reflection) |
| APK SHA-256 | `2c56d48b2170b256b6e6c19f5f7bbe1a803878b6d37d1acff2f7c665702ab9e3` |
| Signer certificate SHA-256 | `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427` (same as v1.0.0–v1.1.3) |
| Signer | `CN=CalcVault, OU=Open Source, O=CalcVault, L=Internet, ST=Internet, C=US` (RSA 4096; APK Signature Scheme v2) |
| Native libraries | unchanged from v1.1.3 (no JNI changes): `libva++.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64`, NDK r27d, stripped, 16 KB page aligned |
| Checks | 65/65 JVM unit tests pass (7 new `GuestCrashStoreTest`, 9 new `ClonedAppFailuresTest`); `testDebugUnitTest assembleRelease` succeeds; `apksigner verify` passes (v2, 1 signer, expected certificate); `zipalign -c -P 16 4` passes; manifest inspected (`versionCode=7`, `versionName=1.1.4`, `largeHeap=true`, same permissions/queries) |
| Not verified | **No on-device or emulator runtime test was performed by the maintainer for v1.1.4**: the launcher-style Home layout/dock, unseen-crash dialog, Settings diagnostics UI, Clipboard copy, Android exit-reason collection on a real device, `largeHeap` effect, and any change in Discord's behavior remain unconfirmed at runtime. Real-device tests by the user confirmed v1.1.3 Clock clone/launch works and that Discord launches, shows its main screen and then crashes (v1.1.3) |

- **Build environment:** compilation, JVM tests, APK/manifest/signature inspection only. Please
  report device results and crashes via GitHub Issues.

## Upgrading

- Install directly over v1.1.0–v1.1.3 (same signing key); existing vault data, cloned apps, clone
  data and PIN remain valid. No re-clone is required.
- On first unlock after upgrading you land on the new launcher-style Home. Vault counts appear as
  dock badges; cloned apps already installed in the virtual space appear in the grid.
- The preferred external launcher (if you chose one) remains in app-private SharedPreferences; its
  picker is now under **Settings → Home launcher**.
- Existing clones are still healed to read-only on load/bind. New diagnostic files are only
  written if a cloned app actually fails (or the last-launch record when you launch a clone).

## Known limitations

- **v1.1.4 features are not device-verified by the maintainer; Discord is not confirmed fixed.**
  See the reality check and Discord status above.
- **Diagnostics are best-effort.** Java reports exist only for uncaught Java exceptions caught by
  the engine's uncaught handlers; native crashes and ANRs rely on Android's
  `getHistoricalProcessExitReasons` (API 30+) and produce a trace only if the system kept one.
  Android 8–10 (API 26–29) have no exit-reason history and only Java reports. Low-memory kills,
  user-swiped tasks and normal exits are not listed as failures. System exit reasons are attributed
  to the last launched clone approximately (5s before to 24h after launch); a failure in another
  stub process during that window may be attributed to the last clone, while Java reports retain
  their guest package. Reports are unencrypted app-private files, can contain sensitive text, and
  are only shared when you copy them yourself.
- **No Google Play Store / GMS / Google account sign-in / purchases.** Apps needing Play services,
  Play Integrity or device attestation may crash, show errors or fail to open for reasons outside
  CalcVault's control.
- **Not encrypted by the vault PIN:** cloned-app APKs and their data (and local crash reports) live
  unencrypted in CalcVault's private storage (normal Android app sandbox, same UID as CalcVault).
  Vault files remain AES-256-GCM encrypted.
- **Not a hardened sandbox or system app hider:** cloned apps run with CalcVault's UID and
  permissions; there is no per-app network blocking; no dangerous runtime permissions (camera,
  microphone, location, contacts, storage, etc.) are granted.
- **Launcher limitations:** the built-in Home screen (v1.1.4) is an original launcher-style vault
  home inside CalcVault, not an Android `HOME` activity and not a replacement system launcher.
  CalcVault cannot programmatically make another app your default home; use **Settings → Home
  launcher → Default home settings** and pick it in Android's UI. Some OEM skins may not expose a
  handler for `ACTION_HOME_SETTINGS` (the app falls back to the main Settings screen or reports
  that it could not open it). Lawnchair must be installed separately.
- PIN only (no biometrics), no encrypted backup/export/import, no PIN recovery. Forgetting the PIN
  loses vault contents; cloned-app data can be removed by clearing app data or uninstalling.
- Flash storage does not guarantee physical erasure of deleted ciphertext or deleted cloned-app
  data.
- Not affiliated with Google, Lawnchair, or any “Calculator Vault” app.

## License and attribution

CalcVault is Apache-2.0. The virtual-space engine is a modified copy of the `lib` module of
[ISEKHON/VirtualApp](https://github.com/ISEKHON/VirtualApp) (based on asLody/VirtualApp and
distributed by the fork under Apache-2.0; license copy in `virtualapp/LICENSE-APACHE-2.0`). The
original asLody/VirtualApp repository does not contain a LICENSE file, so its upstream licensing is
historically ambiguous; CalcVault relies on the fork's Apache-2.0 grant and documents this
provenance in `NOTICE` and `virtualapp/README.md`. The new `GuestCrashStore` and diagnostics code
are original CalcVault code under Apache-2.0. The expanded `ClientTransactionHandler` stub and
mirror/stub classes carry AOSP Apache-2.0 provenance.

The bundled engine and native `libva++.so` also include components under other licenses: Cydia
Substrate hook code (LGPL-3.0-or-later; license copy in `virtualapp/licenses/LGPL-3.0.txt`), MIT
components (And64InlineHook, fake_dlfcn, FreeReflection), fbjni (BSD-style per its bundled source
headers; current upstream Apache-2.0), Epic (Apache-2.0), HiddenApiBypass (Apache-2.0), relinker
(Apache-2.0), and `me.weishu.exposed` artifacts from `android-hacker/exposed` (no LICENSE file in
that repository; related VirtualXposed is GPL-3.0; Xposed module loading is disabled). Lawnchair
is not bundled; it is a separate app under its own license. See [NOTICE](NOTICE) and
[README.md](README.md) for details.
