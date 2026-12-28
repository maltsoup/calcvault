# CalcVault v1.1.6 — Discord/Android 16 connectivity fix and launcher Home aligned with the reference

This release fixes the **Discord on Android 16** crash diagnosed from the user's v1.1.5 diagnostic
report (ConnectivityService rejecting the guest's virtual UID with a `NETWORK_STACK` /
`MAINLINE_NETWORK_STACK` `SecurityException`) and brings the vault's Compose Home closer to the
reference launcher's behavior: a five-slot hotseat with a center gap, no clock widget, a full 4×4
workspace, swipe-up/circular-handle All Apps, long-press Home options (Wallpapers, Home settings,
Lock vault), plus a **Manage Apps** rename.

> **Reality check before installing.** v1.1.6 was built and checked locally with compilation,
> **78 passing JVM unit tests**, and APK/manifest/signature inspection only — **no device or
> emulator run was performed by the maintainer** (emulators were intentionally avoided due to low
> RAM and no device is attached). The connectivity fix is based directly on the user's copied
> v1.1.5 diagnostics report and the Android 16 connectivity sources, but has **not yet been
> re-tested on that device**. The launcher Home changes have also not been verified on a device by
> the maintainer. If Discord or another cloned app still fails, copy the diagnostic report — see
> [“If a cloned app still fails”](#if-a-cloned-app-still-fails).

## Discord/Android 16 connectivity crash — root cause and fix

The user supplied a v1.1.5 diagnostics report for **Discord** (cloned from the phone with all
splits: base, `config.arm64_v8a`, `config.en`, `config.xhdpi` and Krisp splits; targetSdk 36,
Cronet networking) showing:

- Cronet's `NetworkChangeNotifierAutoDetect` → `ConnectivityManagerWrapper.getRawNetworkInfo` →
  `ConnectivityManager.getNetworkInfo(Network)` → `getNetworkInfoForUid(network, Process.myUid(),
  false)`.
- `SecurityException: Requires one of the following permissions:
  android.permission.ACCESS_DOWNLOAD_MANAGER, android.permission.NETWORK_STACK,
  android.permission.MAINLINE_NETWORK_STACK.`

**Why it happened.** VirtualApp hooks libcore so a guest app sees its *virtual* UID from
`Process.myUid()` (the guest's virtual app ID), but the binder call arrives at `system_server`
under CalcVault's *real* host UID. Android 16's `ConnectivityService` checks that any UID argument
passed to `getNetworkInfoForUid` matches the calling process UID (or the caller holds
`NETWORK_STACK`), so a guest-supplied virtual UID is rejected.

**What changed.**
- `ConnectivityStub` now registers `ReplaceUidMethodProxy` hooks that rewrite a guest virtual UID
  (`getVUid()` / base vUID) to CalcVault's real host UID before the call reaches
  `ConnectivityService`, for:
  - `getNetworkInfoForUid` (UID argument index 1 — the path used by public
    `ConnectivityManager.getNetworkInfo(Network)`),
  - `getActiveNetworkForUid` (UID index 0),
  - `getActiveNetworkInfoForUid` (UID index 0).
- `ReplaceUidMethodProxy` is hardened to guard missing/out-of-range/non-`Integer` arguments before
  taking `beforeCall`, because method proxies are matched by method name across overloads.

The hook targets only guest UIDs, leaves real UIDs and any other arguments untouched, and is part
of the existing connectivity binder stub already registered by the engine. No new permission,
SDK, manifest flag, JNI or native-library change is involved.

## Launcher Home aligned with the reference

Behavior-level alignment, implemented independently in Compose with original Material You gradients
and Material icons (no reference assets or decompiled code copied):

- **No clock/search widget** — the workspace is now a plain launcher grid, like the reference
  default layout (which has no clock widget).
- **Full 4×4 workspace** — 16 icons per page starting from page 1 (was 12 on page 1 because of the
  clock/search widget); later pages still hold 16 icons each, with page dots when needed. The
  **Manage Apps** manager icon (renamed from Cloned Apps, badge showing cloned-app count) still
  leads the workspace, followed by cloned apps not hidden from Home.
- **Five-slot hotseat with center gap** — the fixed dock now mirrors the reference hotseat
  positions: **Images** (Gallery slot), **Settings**, **empty center slot**, **Videos** (Record
  slot), **Files** (last slot). CalcVault has no Camera app or the reference's proprietary
  modules, so Files fills the fifth slot instead of Camera.
- **Swipe-up All Apps** — swipe up anywhere on the workspace or tap the circular up-arrow handle
  above the hotseat to open All Apps. Pull down past the top to close; Back, the down arrow and
  the scrim also close it. Search still filters built-in vault apps and cloned apps; the empty
  state quotes the query (`No apps found matching "…"`).
- **Long-press Home options** — long-press empty workspace to open a **Home** dialog with:
  - **Wallpapers** — four original Material You gradient wallpapers (Material You, Dawn, Mist,
    Terra) applied immediately and saved locally.
  - **Home settings** — an **Add new cloned apps to Home** switch (on by default; affects only
    newly cloned/installed apps, updates never move an existing icon, off keeps new clones in All
    Apps only), a button to restore all icons hidden from Home, and a shortcut to the full
    launcher settings in Settings.
  - **Lock vault** — locks immediately (Back on Home also locks).
- **Label rename** — the Cloned Apps manager is now labeled **Manage Apps** in the launcher grid,
  All Apps drawer, detail top bar and related dialogs, matching the reference's guest-apps screen
  title. The tab still lists cloned apps with Enable/disable, Clear cache/data, Stop, Remove,
  storage sizes and diagnostics where available.
- **Local prefs only** — wallpaper choice (`vault_launcher` / `wallpaper_id`) and
  "Add new cloned apps to Home" (`vault_launcher` / `add_new_to_home`) are stored in app-private
  SharedPreferences next to `hidden_home_packages`. No network access.

**Remaining differences from the reference Home (intentional):** CalcVault's workspace does not
include the reference's proprietary built-in modules (Icon Disguise, How to hide, Arrows Game,
Browser, H5 game, No Ads/Purchase/RateUs/Personal Center), has no Camera/Gallery module, and its
All Apps drawer lists CalcVault's built-in vault apps plus cloned apps rather than phone apps with
Hide/Dual badges and the import prompt. The reference's default workspace top-row modules are
therefore represented by the **Manage Apps** shortcut; the reference launcher is also not copied
or bundled.

## Tests

- **New `LauncherModelTest` cases** (11 JVM tests total, +3): five-slot hotseat layout with center
  gap (Manage Apps not in dock), full 4×4 first-page capacity (16 icons), `hiddenPackagesAfterInstall`
  behavior for new installs vs updates with the Add-new-to-Home setting on/off, and wallpaper key
  round-trip with safe fallback to Material You for null/blank/unknown keys.
- Updated existing page-capacity expectations to 16 icons on page 1.
- **Full suite: 78/78 JVM unit tests pass** across 10 test classes (3 calculator helpers, 11
  calculator engine, 5 PIN throttle, 5 vault crypto, 4 transaction-handler signatures, 13 launch
  diagnostics, 8 read-only cloned-APK, 9 crash store, 9 cloned-app failures, 11 launcher model).
- Lint (`lintVitalRelease`) and release build pass.

## Permissions and manifest changes

- **No permission or manifest changes** in v1.1.6.
- Permission set remains: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`,
  `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `REORDER_TASKS`, plus AndroidX's
  signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. No dangerous runtime permissions.
- `<queries>` unchanged (`MAIN`/`LAUNCHER` and `MAIN`/`HOME`); `QUERY_ALL_PACKAGES` is still not
  requested. `usesCleartextTraffic="true"` and `largeHeap="true"` are unchanged.
- `versionCode` is now **9** and `versionName` is **1.1.6**; label remains `Calculator`.
- No changes to vault encryption, PIN/lockout, `FLAG_SECURE`, auto-lock lifecycle, vault formats,
  clone installation/storage, diagnostics format, or the engine's native library (`libva++.so` is
  unchanged).

## If a cloned app still fails

1. Install v1.1.6 over v1.1.5 (same signing key; vault and clones are kept; no re-clone needed).
2. **Discord** — launch it once from Home or Manage Apps. If it now stays open past the main
   screen, the connectivity fix worked; if it still crashes or closes, return to CalcVault (unlock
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
| Version | `1.1.6` (versionCode 9) |
| Min / target SDK | 26 / 35 |
| Label | `Calculator` |
| APK size | 14,058,086 bytes (~13.41 MiB; minification/resource shrinking still disabled for VirtualApp reflection) |
| APK SHA-256 | `9c27cf12e833354e27bcf14e06e385b43e9af6fa5aa57c1cf9c55e3309096d1b` |
| Signer certificate SHA-256 | `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427` (same as v1.0.0–v1.1.5) |
| Signer | `CN=CalcVault, OU=Open Source, O=CalcVault, L=Internet, ST=Internet, C=US` (RSA 4096; APK Signature Scheme v2, 1 signer) |
| Native libraries | unchanged from v1.1.3–v1.1.5 (no JNI changes): `libva++.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64`, NDK r27d, stripped, 16 KB page aligned |
| Checks | 78/78 JVM unit tests pass across 10 classes; `testDebugUnitTest assembleRelease lintVitalRelease` succeeds; `apksigner verify` passes (v2, 1 signer, expected certificate); `zipalign -c -P 16 4` passes; manifest inspected (`versionCode=9`, `versionName=1.1.6`, same permissions, `largeHeap=true`, `usesCleartextTraffic=true`, same queries) |
| Not verified | **No on-device or emulator runtime test was performed by the maintainer for v1.1.6**: whether the Connectivity UID rewrite lets Discord (or other Cronet/ConnectivityManager-using guests) run past the main screen on Android 16, the ConnectivityService UID-matching behavior on other API levels, the aligned launcher Home (five-slot hotseat, swipe-up All Apps, long-press Home options, wallpaper picker, Home settings, Add-new-to-Home, pull-down-to-close, `Manage Apps` rename) and v1.1.5's Clock/diagnostics changes remain unconfirmed at runtime. Real-device tests by the user confirmed v1.1.3 Clock clone/launch works, Clock's Android 16 options-menu crash (addressed in v1.1.5), and Discord launching, showing its main screen and then crashing with the connectivity stack trace above (addressed here) |

- **Build environment:** compilation, JVM tests, APK/manifest/signature inspection only. Please
  report device results and crashes via GitHub Issues.

## Upgrading

- Install directly over v1.1.0–v1.1.5 (same signing key); existing vault data, cloned apps, clone
  data and PIN remain valid. No re-clone is required.
- On first unlock after upgrading you land on the aligned launcher Home. Existing cloned apps
  remain on the workspace unless previously removed from Home; hidden icons can be restored from
  **Home settings** (long-press empty Home → Home settings). The wallpaper defaults to Material You
  until changed in **Wallpapers**.
- The renamed **Manage Apps** tab/grid icon replaces the Cloned Apps label; behavior is unchanged.

## Known limitations

- **v1.1.6 changes are not device-verified by the maintainer; the Discord connectivity fix is not
  yet confirmed on-device.** See the reality check and verification table above.
- **Connectivity rewrite scope:** only ConnectivityService calls that pass an explicit guest UID
  are rewritten (`getNetworkInfoForUid`, `getActiveNetworkForUid`,
  `getActiveNetworkInfoForUid`). Other binder calls that pass package names are handled by the
  engine's existing package-name rewriting; calls with other UID-bearing arguments that normal
  public connectivity APIs do not use (such as `getConnectionOwnerUid` or
  `requestRouteToHostAddress`) are not hooked. If another connectivity/network stack still rejects
  a guest UID, a new diagnostic report will be needed.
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
  reports and launcher preferences such as hidden icons, wallpaper and Home settings) live
  unencrypted in CalcVault's private storage (normal Android app sandbox, same UID as CalcVault).
  Vault files remain AES-256-GCM encrypted.
- **Not a hardened sandbox or system app hider:** cloned apps run with CalcVault's UID and
  permissions; there is no per-app network blocking; no dangerous runtime permissions (camera,
  microphone, location, contacts, storage, etc.) are granted.
- **Launcher limitations:** the built-in Home screen (aligned in v1.1.6) is an original
  launcher-style vault home inside CalcVault, not an Android `HOME` activity and not a replacement
  system launcher. CalcVault cannot programmatically make another app your default home; use
  **Settings → Home launcher → Default home settings** and pick it in Android's UI. Some OEM skins
  may not expose a handler for `ACTION_HOME_SETTINGS` (the app falls back to the main Settings
  screen or reports that it could not open it). Lawnchair must be installed separately. The Home
  wallpaper options are original Material You gradients, not photos or reference wallpapers.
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
