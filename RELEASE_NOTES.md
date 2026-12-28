# CalcVault v1.1.5 — rebuilt launcher-style vault Home, Clock task-reorder fix, diagnosable launch failures

This release rebuilds the vault's landing screen into a fuller launcher-style Home (swipeable
workspace pages, fixed dock, All Apps drawer with search and long-press app menus), fixes the
reported **Clock** crash on Android 16 (`moveTaskToFront` without `REORDER_TASKS`), and makes
cloned-app failures — including launch failures and engine-process exits — visible and copyable
while the vault stays unlocked.

> **Reality check before installing.** v1.1.5 was built and checked locally with compilation, **75
> passing JVM unit tests**, and APK/manifest/signature inspection only — **no device or emulator
> run was performed by the maintainer** (emulators were intentionally avoided due to low RAM and no
> device is attached). Real-device tests by the user confirmed that **Clock** clones and launches on
> v1.1.3, that Clock's options menu crashed on Android 16 with
> `SecurityException: Permission Denial: moveTaskToFront() ... requires
> android.permission.REORDER_TASKS`, and that **Discord** clones, launches, shows its main screen
> and then crashes. The Clock fix follows Android's documented permission requirement and the
> reported stack trace, but has **not** been re-tested on that device. Discord's root cause is
> **still not confirmed or fixed**; v1.1.4/v1.1.5 diagnostics are intended to capture it. The
> rebuilt launcher Home and the new diagnostics UI/polling have **not** been verified on a device
> by the maintainer. If a clone fails, copy the diagnostic report — see
> [“If Clock, Discord or another cloned app still fails”](#if-clock-discord-or-another-cloned-app-still-fails).

## User request for this release

The user asked for the vault to be a real launcher where vault options and cloned apps are
first-class launcher apps (not a pretend launcher), for the cloned Clock crash to be fixed, and
for Discord failures to be diagnosable and copyable. The launcher Home is implemented
independently in Compose with original layout, Material colors and Material icons; **no Google
Calculator, AOSP Launcher3, reference-app assets or code are copied**. CalcVault still does not
bundle another launcher (such as Lawnchair), and remains an internal launcher-style vault home, not
an Android `HOME` activity.

## What's new in v1.1.5

### Rebuilt launcher-style vault Home
- **Swipeable workspace pages** — a `HorizontalPager` workspace backed by an original dynamic-color
  wallpaper gradient with soft radial glows. Page 1 holds the clock/date widget, a circular lock
  button, a search pill and a four-column grid starting with the **Cloned Apps** manager icon
  (count badge) followed by cloned app icons. Later pages hold 16 icons each and page-indicator
  dots appear when there is more than one page. If there are no cloned apps, a hint card opens
  Cloned Apps (or explains that the virtual-space engine could not start).
- **Page-0 widget** — a large light-weight 64sp clock (`HH:mm`) and live date refreshed every 15
  seconds from device local time, a lock button, and a launcher-style **Search apps** pill that
  opens All Apps with the search field focused.
- **Fixed dock** — a rounded translucent dock on every page holds **Images**, **Videos**, **Files**
  and **Settings** as app icons, with count badges for images, videos, files and (on the workspace
  icon) cloned apps.
- **All Apps drawer** — opens from the search pill or the **All apps** handle (or search widget)
  with a slide/fade animation. It lists the five built-in vault apps first (Images, Videos, Files,
  Cloned Apps, Settings) and then every installed cloned app, with case-insensitive search over
  app labels, ids and package names. Back or the down arrow closes the drawer before the vault's
  Back handler runs.
- **Long-press icon menus** — long-pressing any icon on Home or in All Apps opens a dropdown with
  **Open**, **Add to Home** / **Remove from Home** (cloned apps only) and **App info**. Removing a
  clone from Home only hides its Home shortcut: the app stays installed, remains in All Apps and
  Cloned Apps, and reappears on Home after an update/reinstall. Hidden package names are stored
  locally in app-private SharedPreferences (`vault_launcher` / `hidden_home_packages`, sorted and
  newline-encoded).
- **App info dialogs** — built-in vault apps show a description; cloned apps show package name and
  an explicit reminder that cloned apps run under Calculator's identity, store their data
  unencrypted in Calculator's private storage (outside the vault PIN boundary), and can be managed
  in Cloned Apps.
- **Launching state and navigation** — a cloned app shows a dimmed overlay/spinner while
  launching; detail screens keep the top bar with back and lock buttons and the bottom navigation
  bar stays removed. Icon clicks, dock clicks, drawer search, page swipes and long-press menus are
  wired through pure, JVM-tested layout/filter helpers (`LauncherModel.kt`).
- **Settings wording fix** — the external **Home launcher** card now says it opens a chosen launcher
  “from here” and explains that CalcVault's own launcher-style Home (pages, dock, All Apps, search)
  is built in and stays inside Calculator. The picker was already Settings-only.

### Clock crash fix (Android 16 `REORDER_TASKS`)
- **Skip unnecessary reorder** — in `ActivityStack` the engine no longer calls
  `moveTaskToFront` when the reused task is the same task the activity is starting from; that call
  was unnecessary and Android 16 rejects it without `REORDER_TASKS`.
- **Never crash on denied reorder** — any remaining `moveTaskToFront` call is wrapped in
  `try/catch` for `SecurityException`/`Throwable`, logs a warning via `VLog.w`, and falls through
  to starting the activity on the task instead of throwing out of the guest's
  `startActivityForResult` call.
- **Manifest permission** — CalcVault now declares the normal install-time
  `android.permission.REORDER_TASKS` permission so the engine can bring an existing virtual task to
  the front. No dangerous runtime permission or prompt is added, and no re-clone is needed.

### Diagnostics that catch failures while unlocked
- **Polling instead of one-shot unlock check** — `VaultScreen` checks
  `ClonedAppDiagnostics.latestUnseen` every 2 seconds while the vault is composed (on
  `Dispatchers.IO`) and again on `ON_RESUME`, closing the gap where a clone died before
  Calculator left the foreground. **Settings → Cloned-app diagnostics** refreshes every 3 seconds
  and lists up to 8 recent entries.
- **Engine-side launch failures are recorded** — `GuestCrashStore` gained
  `writeLaunchFailure` / `writeLaunchFailureAt` / `formatLaunchFailure` and a `Kind:` header
  (`crash` or `launch`; missing headers default to `crash`). `ClonedAppDiagnostics.recordLaunchFailure`
  writes a `Kind: launch` report with host process, host version, Android API/release, device,
  guest label, recorded launch time and the engine error text. `VirtualSpaceController.launch`
  records both immediate launch errors and late callback errors, and the unseen-failure dialog
  uses the title **“Cloned app didn't open”** for launch failures (vs **“Cloned app stopped”** for
  crashes/exits). Launch failures appear in Settings and copied reports like crashes.
- **Broader exit-reason capture** — on Android 11+ (API 30+) exit-reason collection now includes
  the `:x` engine process as well as guest stub processes (`:p0`, …), labelled “engine process”,
  reads up to 32 history entries, and classifies failures with `isFailureExitReason(reason, status)`:
  Java crash, native crash, ANR, initialization failure, excessive resource usage, dependency died,
  unknown/other, fatal `SIGNALED` exits (non-zero status other than SIGKILL 9 / SIGTERM 15), and
  non-zero `EXIT_SELF` exit codes. Normal user/package/freezer stops and low-memory kills remain
  excluded so closing a working clone does not raise a false notice.
- **Cleaner copyable detail** — the crash/launch dialog no longer repeats the headline when the
  report body already begins with it; diagnostics store new launch-failure reports alongside crash
  reports under the same bounds (newest 8 files, max 48K chars each).
- **Still local-only** — no new SDK, no network transmission, no upload. Reports remain
  unencrypted app-private files outside the vault PIN boundary and are copied to the clipboard only
  when you tap **Copy details** / **Copy reports**.

### Tests
- **New `LauncherModelTest`** (8 JVM tests): hidden-package filtering, empty-Home lead icon, page
  capacities/order, four-column row splitting, All Apps ordering and search (labels, package names,
  vault-only matches, blank query, no results), stable unique keys, dock contents and hidden
  package preference encoding/decoding/sanitising.
- **`GuestCrashStoreTest`** (9 JVM tests, +2): launch-failure round-trip and `Kind:` distinction
  from crashes, plus launch-failure formatting, sanitisation, bounds and null handling.
- **`ClonedAppFailuresTest`** (9 JVM tests, updated): SIGKILL/SIGTERM and low-memory/user/system
  stops excluded, fatal signals and non-zero `EXIT_SELF` included, new exit descriptions and
  `Launch failed` kind label.
- **Full suite: 75/75 JVM unit tests pass** across 10 test classes (3 calculator helpers, 11
  calculator engine, 5 PIN throttle, 5 vault crypto, 4 transaction-handler signatures, 13 launch
  diagnostics, 8 read-only cloned-APK, 9 crash store, 9 cloned-app failures, 8 launcher model).

## Permissions and manifest changes

- **Added `android.permission.REORDER_TASKS`** — a normal install-time permission (not a dangerous
  runtime permission) so the engine can bring an existing cloned-app task to the front on Android
  16.
- Permission set is now: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`,
  `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `REORDER_TASKS`, plus AndroidX's
  signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. No dangerous runtime permissions.
- `<queries>` is unchanged (`MAIN`/`LAUNCHER` and `MAIN`/`HOME`); `QUERY_ALL_PACKAGES` is still not
  requested. `usesCleartextTraffic="true"` and `largeHeap="true"` are unchanged.
- `versionCode` is now **8** and `versionName` is **1.1.5**; label remains `Calculator`.
- Added the Compose `androidx.compose.animation:animation` dependency (version managed by the
  existing Compose BOM) for the All Apps drawer animation.
- No changes to vault encryption, PIN/lockout, `FLAG_SECURE`, auto-lock lifecycle, vault formats,
  clone installation/storage or the engine's native library (`libva++.so` is unchanged).

## Discord status

The user reported that Discord clones, launches, displays its main screen, and then crashes. The
maintainer still has no device/emulator to reproduce it and no crash log; **no specific Discord
root cause has been confirmed or fixed** in v1.1.5. Static inspection of the user's Discord 359.24
XAPK (base 80MB + `config.arm64_v8a` 140MB native libs + config splits + Krisp splits, targetSdk 36,
React Native/Hermes, custom `AppComponentFactory`, `largeHeap=true`) did not isolate a definite
cause; note also that the manual **Install APK** picker accepts only a single APK, so a base-only
Discord install lacks its native libraries — clone Discord from the phone so all splits are copied.
v1.1.5 focuses on making the failure visible: polling while unlocked, engine launch-failure
reports, the `:x` engine process in exit reasons, broader fatal exit reasons (including signals and
non-zero self-exits), and launch-failure dialog/report support.

## If Clock, Discord or another cloned app still fails

1. Install v1.1.5 over v1.1.4 (same signing key; vault and clones are kept; no re-clone needed).
2. If Clock's options menu still fails, or Discord stops/fails to open, return to CalcVault (unlock
   with your PIN if needed).
3. While the vault is unlocked, a **“Cloned app stopped”** or **“Cloned app didn't open”** dialog
   should appear within a few seconds (it also checks on resume). Tap **Copy details**.
   - If it was dismissed or does not appear, open **Settings → Cloned-app diagnostics**, tap the
     newest entry, or tap **Copy reports** (refreshes every 3 seconds; up to 8 entries).
   - System exit reasons require Android 11+ (API 30+). Engine-captured Java and launch-failure
     reports exist on all supported versions (Android 8+). Native crashes/ANRs may show only the
     exit reason and signal if Android did not retain a tombstone/ANR trace.
4. Open a GitHub issue and paste the copied report (review it first — it can include paths and
   package names), along with:
   - phone model, Android version and OEM/ROM build;
   - the affected app's package name/version and whether it was cloned from the phone (with all
     splits) or installed from a single APK file;
   - what you saw (how long the screen stayed up, any on-screen error or snackbar text);
   - if no diagnostic entry appears at all, `adb logcat` lines captured while launching, filtered
     for `CalcVault`, `TransactionHandlerProxy`, `TransactionHandlerStub`, `VClientImpl`,
     `VirtualActivityStack`, `VActivityManager`, `VirtualCore`, `PackageParserCompat`,
     `ClonedApkFiles`, `HiddenApiBypass`, `ActivityTaskManager`, `AndroidRuntime` and
     `TransactionExecutor`.

## Verification

| | |
|---|---|
| Package | `io.github.maltsoup.calcvault` |
| Version | `1.1.5` (versionCode 8) |
| Min / target SDK | 26 / 35 |
| Label | `Calculator` |
| APK size | 14,041,702 bytes (~13.39 MiB; minification/resource shrinking still disabled for VirtualApp reflection) |
| APK SHA-256 | `c9688ea350b15e036bf2f76bf10021113ef8106b2d82f8f0459b3f49488a8dda` |
| Signer certificate SHA-256 | `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427` (same as v1.0.0–v1.1.4) |
| Signer | `CN=CalcVault, OU=Open Source, O=CalcVault, L=Internet, ST=Internet, C=US` (RSA 4096; APK Signature Scheme v2, 1 signer) |
| Native libraries | unchanged from v1.1.3/v1.1.4 (no JNI changes): `libva++.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64`, NDK r27d, stripped, 16 KB page aligned |
| Checks | 75/75 JVM unit tests pass across 10 classes; `testDebugUnitTest assembleRelease lintVitalRelease` succeeds; `apksigner verify` passes (v2, 1 signer, expected certificate); `zipalign -c -P 16 4` passes; manifest inspected (`versionCode=8`, `versionName=1.1.5`, `REORDER_TASKS`, `largeHeap=true`, `usesCleartextTraffic=true`, same queries) |
| Not verified | **No on-device or emulator runtime test was performed by the maintainer for v1.1.5**: the rebuilt launcher Home (pages, dock, All Apps drawer/search, long-press menus, hidden-from-Home persistence, focus/animation behaviour), the Clock `moveTaskToFront` fix on Android 16, the dialog/Settings polling, launch-failure reports, `:x` engine-process exit reasons, and any change in Discord's behaviour remain unconfirmed at runtime. Real-device tests by the user confirmed v1.1.3 Clock clone/launch works, Clock's Android 16 options-menu crash, and that Discord launches, shows its main screen and then crashes (v1.1.3) |

- **Build environment:** compilation, JVM tests, APK/manifest/signature inspection only. Please
  report device results and crashes via GitHub Issues.

## Upgrading

- Install directly over v1.1.0–v1.1.4 (same signing key); existing vault data, cloned apps, clone
  data and PIN remain valid. No re-clone is required.
- On first unlock after upgrading you land on the rebuilt launcher-style Home. Vault counts appear
  as dock badges; cloned apps already installed in the virtual space appear on the workspace
  (unless previously removed from Home) and in All Apps.
- `REORDER_TASKS` is an install-time permission granted automatically on install/update; Android
  does not show a runtime prompt for it.
- Existing clones are still healed to read-only on load/bind. The new `Kind: launch` reports are
  only written if a launch fails; crash polling only reads local files/prefs and Android's
  exit-reason history while the vault is unlocked.

## Known limitations

- **v1.1.5 features are not device-verified by the maintainer; Discord and Clock are not confirmed
  fixed on-device.** See the reality check, Clock fix and Discord status above.
- **Diagnostics are best-effort.** Java reports exist only for uncaught Java exceptions caught by
  the engine's uncaught handlers; launch reports only capture errors returned by the engine's
  launch path/callback; native crashes and ANRs rely on Android's
  `getHistoricalProcessExitReasons` (API 30+) and produce a trace only if the system kept one.
  Android 8–10 (API 26–29) have no exit-reason history and only engine-captured Java/launch
  reports. Low-memory kills, user-swiped tasks, normal exits and user/package/freezer stops are not
  listed as failures. System exit reasons are attributed to the last launched clone approximately
  (5s before to 24h after launch); a failure in another stub or engine process during that window
  may be attributed to the last clone, while Java/launch reports retain their guest package.
  Reports are unencrypted app-private files, can contain sensitive text, and are only shared when
  you copy them yourself.
- **No Google Play Store / GMS / Google account sign-in / purchases.** Apps needing Play services,
  Play Integrity or device attestation may crash, show errors or fail to open for reasons outside
  CalcVault's control.
- **Not encrypted by the vault PIN:** cloned-app APKs and their data (and local crash/launch
  reports and launcher hidden-app preferences) live unencrypted in CalcVault's private storage
  (normal Android app sandbox, same UID as CalcVault). Vault files remain AES-256-GCM encrypted.
- **Not a hardened sandbox or system app hider:** cloned apps run with CalcVault's UID and
  permissions; there is no per-app network blocking; no dangerous runtime permissions (camera,
  microphone, location, contacts, storage, etc.) are granted.
- **Launcher limitations:** the built-in Home screen (v1.1.5) is an original launcher-style vault
  home inside CalcVault, not an Android `HOME` activity and not a replacement system launcher.
  CalcVault cannot programmatically make another app your default home; use **Settings → Home
  launcher → Default home settings** and pick it in Android's UI. Some OEM skins may not expose a
  handler for `ACTION_HOME_SETTINGS` (the app falls back to the main Settings screen or reports
  that it could not open it). Lawnchair must be installed separately.
- **Manual APK install is single-APK only** (no split/XAPK support); clone split-APK apps such as
  Discord from the phone's installed-app list instead.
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
provenance in `NOTICE` and `virtualapp/README.md`. The `GuestCrashStore`, diagnostics code and
launcher Home/model/preferences code are original CalcVault code under Apache-2.0. The expanded
`ClientTransactionHandler` stub and mirror/stub classes carry AOSP Apache-2.0 provenance.

The bundled engine and native `libva++.so` also include components under other licenses: Cydia
Substrate hook code (LGPL-3.0-or-later; license copy in `virtualapp/licenses/LGPL-3.0.txt`), MIT
components (And64InlineHook, fake_dlfcn, FreeReflection), fbjni (BSD-style per its bundled source
headers; current upstream Apache-2.0), Epic (Apache-2.0), HiddenApiBypass (Apache-2.0), relinker
(Apache-2.0), and `me.weishu.exposed` artifacts from `android-hacker/exposed` (no LICENSE file in
that repository; related VirtualXposed is GPL-3.0; Xposed module loading is disabled). Lawnchair
is not bundled; it is a separate app under its own license. See [NOTICE](NOTICE) and
[README.md](README.md) for details.
