# CalcVault

A working **Material You calculator** with a hidden, encrypted vault for photos, videos and files —
plus an **experimental virtual space** for cloning and running other Android apps inside CalcVault.

CalcVault is an original, open-source Android app written in Kotlin with Jetpack Compose and Material 3.
It is designed to look and feel like a modern calculator app; type your PIN and press `=` to open the
private space behind it. Unlocking lands on a built-in **Home** launcher modeled on
Lawnchair/Launcher3: an original launcher drawn in Compose over a full-screen gradient wallpaper,
with a 4×4 workspace for cloned app icons, a transparent icon-only five-slot dock (**Images**,
**Settings**, **Manage Apps**, **Videos**, **Files**), a page indicator when there are multiple
pages, and a translucent **All Apps** drawer with a pill search field opened by swiping up anywhere
on Home. Long-press empty Home for wallpapers, Home settings and locking the vault; long-press any
icon for launcher options (open, add/remove cloned apps from Home, app info). A picker for external
home launchers already installed on your phone (such as Lawnchair, if you have installed it) lives
in Settings. No Lawnchair, AOSP Launcher3 or reference-app code, resources or icons are bundled.
Vault contents stay on your device and are encrypted at rest. There are no accounts, no ads, no
analytics and no tracking; cloned-app crash and launch-failure reports are kept locally on the
device and are never uploaded.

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
- **Home launcher** (default landing screen, rebuilt in v1.1.8 in Lawnchair/Launcher3 style): an
  original launcher drawn in Compose from Material colors, layout and icons. A full-screen dynamic
  wallpaper gradient with soft radial glows backs:
  - **4×4 workspace pages** — four columns by four rows (16 cloned app icons per page), no clock
    or search widget, icons spread across the full grid. All built-in vault destinations live in
    the dock, so the workspace starts clean; with no cloned apps a quiet caption replaces the
    grid, and with no virtual-space engine a caption explains that it could not start. Later
    pages appear automatically with 16 cloned apps each and a page indicator above the dock.
  - **Transparent five-icon dock** — **Images**, **Settings**, **Manage Apps**, **Videos**,
    **Files**, with dock labels hidden like Lawnchair's hotseat. Manage Apps fills the middle slot
    and sits with Images/Settings on the left and Videos/Files on the right, mirroring the
    reference launcher's five-slot positions (Gallery, Settings, center, Record, Camera slot,
    since CalcVault has no Camera app). No dock pill background, count badges or up-arrow handle.
  - **All Apps drawer** — swipe up anywhere on Home (workspace or dock) to open a translucent scrim
    over the wallpaper with a pill search field and a 4-column app grid listing every built-in
    vault app (Images, Videos, Files, Manage Apps, Settings) first and then all cloned apps, with
    case-insensitive search over app labels and package names. Pull down past the top of the grid
    or press Back to close it.
  - **Long-press Home options** — long-press empty workspace for a floating panel with
    **Wallpapers** (four original Material You gradient wallpapers: Material You, Dawn, Mist,
    Terra), **Home settings** (an **Add new cloned apps to Home** switch, default on, which only
    affects new installs; a button to restore icons hidden from Home; and a shortcut to launcher
    settings) and **Lock vault**.
  - **Long-press icon menu** — Open, **Remove from Home** / **Add to Home** (cloned apps only; this
    only hides/shows the Home shortcut, the app stays installed, remains in All Apps and Manage
    Apps, and stays where it is on updates), and **App info**. The App info dialog explains that
    only vault items are PIN-encrypted; cloned apps store their data unencrypted in CalcVault's
    private storage and can be managed in Manage Apps.
  - Home layout state is stored locally in app-private SharedPreferences (`vault_launcher`:
    `hidden_home_packages`, `wallpaper_id`, `add_new_to_home`); no network access is involved.
    Status and navigation bar icons are white over the wallpaper on Home and follow the app theme
    on detail screens. Detail screens have a back arrow and lock button in the top bar (the bottom
    navigation bar is gone); Back closes All Apps/overlays, Back on a detail screen returns to
    Home, Back on Home locks the vault.
  - **Honest scope** — the built-in Home is a Compose launcher-style screen inside CalcVault, not
    an Android `HOME` activity. It does not yet implement drag-and-drop icon repositioning,
    folders, app widgets, icon packs or notification dots, and it lists vault/cloned apps rather
    than phone home-screen apps. No Google Calculator, AOSP Launcher3, Lawnchair or reference-app
    assets or code are copied. The reference's proprietary built-in modules (Icon Disguise, How
    to hide, Arrows Game, Browser, H5 game, ads/purchase/rate modules) and Camera/Gallery are not
    replicated; Manage Apps and Files stand in for them.
- **Launcher picker** (in **Settings**): lists home launchers already installed on the phone
  (detected through the `HOME` intent, for example Lawnchair when you install it separately). You
  can pick a preferred launcher, open it with **Open**, or jump to Android's default-home screen
  with **Default home settings**. If Lawnchair is not installed, an optional **Get Lawnchair**
  button opens its GitHub releases page in your browser. CalcVault does not bundle or modify the
  Lawnchair app. Opening another launcher leaves Calculator, so the vault locks automatically; the
  chosen launcher package name is stored in app-private preferences.
- **Images**: encrypted grid of thumbnails, zoomable full-screen viewer (pinch/double-tap).
- **Videos**: encrypted grid with thumbnails and duration, in-app player.
- **Files**: encrypted list; open documents in another app via a temporary FileProvider copy.
- **Settings**: change PIN, lock now, theme mode, home launcher, storage statistics, cloned-app
  diagnostics, app info.
- **Locking**: Back from a detail screen returns to the Home screen; Back on Home, the lock button,
  or leaving the app (except while a system picker or an external viewer is open) locks immediately
  and wipes the key from memory.

### Virtual space (experimental, Manage Apps)
- **Clone apps from the phone** — lists launchable apps and copies the chosen app (base APK and
  split APKs, preserving manifest split names and checking each split file is readable) into a
  private copy inside CalcVault. Split metadata is validated at install and normalized before
  launch; inconsistent split metadata degrades to a base-only load instead of crashing the
  framework. Tapping an app that is already cloned updates the virtual copy from the phone.
- **Install an APK file** — the “Install APK” button opens the system file picker and installs a
  standalone APK into the virtual space. (Split-APK bundles picked as a single file are not
  supported; clone those from the phone instead.)
- **Run cloned apps** — tap a cloned app on Home or in the Manage Apps manager to launch it in the
  virtual space. Calculator goes to the background, so the vault **locks automatically**; returning
  to Calculator requires the PIN again. Launch failures are reported back to the app and shown in a
  snackbar (with a short reason where available) instead of leaving a silent blank screen.
- **Remove cloned apps** — the trash button deletes the virtual copy and its data inside the
  virtual space. The app installed on the phone and its data are not touched.
- **Engine** — powered by a patched fork of [VirtualApp](https://github.com/ISEKHON/VirtualApp)
  (based on asLody/VirtualApp; Xposed support disabled). Cloned apps run under CalcVault's UID
  with the engine remapping file paths, package lookups and Android components to per-clone data
  directories in CalcVault's private storage.
- **Black-screen launch fixes (v1.1.1)** — the activity transaction proxy now implements the full
  union of hidden `ClientTransactionHandler` overloads for API 28–36 with exact binary parameter
  types (including splash-screen, picture-in-picture, window-context and relaunch callbacks), and a
  JVM test locks those signatures down. The guest process also refreshes Android's hidden
  `NetworkSecurityConfigProvider` after binding an application (API 30+), which avoids
  `TrustManagerFactory` failures in network-using cloned apps. These fixes are based on AOSP
  signatures and runtime logs from similar VirtualApp forks. The Home/Launcher/cloned-app-list UI
  was confirmed on a user's device in v1.1.1; cloned-app launch was confirmed later on a real device
  with Clock in v1.1.3.
- **Launch diagnostics and NPE hardening (v1.1.2)** — after a real-device v1.1.1 test showed
  `The cloned app could not be prepared: NullPointerException` when opening Clock, the
  launch-preparation path was hardened. The snackbar now names the failing step and exception
  detail (`... at step '<step>': <Exception>: <detail>`), the vulnerable task-id lookup no longer
  unboxes `null` from reflection (falls back to `-1`), task affinity no longer dereferences a
  missing `ActivityInfo.applicationInfo`, a missing activity `ApplicationInfo` is resolved from the
  guest package manager, guest binding checks every required object and always releases its lock,
  and the bogus one-element `splitNames` workaround was removed. Split names/paths/isolated-loading
  metadata are validated and normalized so `LoadedApk` only receives a complete, consistent set or
  a base-only package. Verification is JVM tests plus APK/manifest inspection.
- **Writable-dex fix (v1.1.3)** — the v1.1.2 diagnostics worked on a real device: opening Clock
  now reached guest binding and reported
  `SecurityException: Writable dex file '/data/user/0/io.github.maltsoup.calcvault/virtual/data/app/com.google.android.deskclock/base.apk' is not allowed.`
  Android 14+ refuses to load dex code from an APK the app can write to, and the engine was
  copying cloned base/split APKs into its private storage and then chmod-ing them to `755`
  (owner-writable). v1.1.3 stores cloned base and split APKs read-only (all write permission bits
  cleared; no write access for the app): copies are
  staged as read-only temp files in the package directory and moved into place with an atomic
  rename (updates can therefore replace old read-only files), stale splits/staging files are
  cleaned up, and existing clones are healed to read-only both when packages load at startup and
  before binding a guest process. No re-clone is normally needed. Verification for v1.1.3 was 49
  JVM tests plus APK/manifest inspection; the user's real-device test then confirmed that cloning
  and launching **Clock** works on v1.1.3.
- **Cloned-app crash diagnostics (v1.1.4)** — when an uncaught Java exception kills a cloned app's
  stub process (`:p0`, `:p1`, …), the engine's uncaught-exception handler now writes a bounded
  report (time, guest package, guest process/thread, host stub process name, device/Android
  API/ABI, guest target SDK and base/split/native-lib paths, and the stack trace; max 48K chars,
  newest 8 kept) to the host's
  private `filesDir/guest-crashes/` before the process exits. On Android 11+ (API 30+) CalcVault
  also reads Android's own `getHistoricalProcessExitReasons` for its stub processes (excluding the
  `:x` engine process), picking up Java crashes, native crashes (with signal and tombstone when the
  system kept one), ANRs and initialization failures, with a bounded trace of at most 24KB where
  Android provides one. Duplicate `REASON_CRASH` entries are folded into the Java report. The newest
  failure from the last launched clone is shown in a dialog after the next unlock; **Settings →
  Cloned-app diagnostics** lists recent failures with details, **Copy** and **Clear**. The last
  launched app is recorded locally (`cloned-app-last-launch.txt`) so system exit reasons can be
  attributed to it; attribution is approximate for up to 24 hours after a launch, and Android
  exit-reason history only exists on API 30+. Everything stays on the device and is only copied to
  the clipboard when you tap Copy; it is never uploaded.
- **Large-heap host (v1.1.4)** — the host `<application>` now sets `android:largeHeap="true"`.
  Cloned apps run inside CalcVault's stub processes, so an app that requests a large heap (for
  example large React Native apps such as Discord) otherwise only got the host's normal heap
  ceiling. This raises that ceiling for all host processes; it is not a promise that a given app
  will fit in memory.
- **Clock task-reorder crash fix (v1.1.5)** — a real-device report on Android 16 showed Clock
  throwing `SecurityException: Permission Denial: moveTaskToFront() ... requires
  android.permission.REORDER_TASKS` from its options menu. The engine now (1) skips calling
  `moveTaskToFront` when the task being started is already the source/front task, and (2) guards
  any remaining reorder with `try/catch` (`SecurityException`/`Throwable`, logged via `VLog`) so a
  denied reorder falls through to starting the activity on the task instead of crashing the guest.
  The host manifest also declares the normal install-time `REORDER_TASKS` permission. No re-clone
  is needed. This fix has not been verified on a device by the maintainer.
- **More diagnosable failures (v1.1.5)** — cloned-app diagnostics now:
  - **poll while unlocked** (every 2 seconds in the vault shell, plus on `ON_RESUME`) instead of
    only once on unlock, so failures that happen before Calculator leaves the foreground are not
    missed; **Settings → Cloned-app diagnostics** refreshes every 3 seconds and lists up to 8
    recent entries;
  - record **engine-side launch failures** (for example `launchApp` errors or late launch-callback
    errors) as bounded `Kind: launch` reports in the same local `guest-crashes` store, shown in a
    **“Cloned app didn't open”** dialog and included in copied reports;
  - include the engine process (`:x`) as well as guest stub processes (`:p0`, …) when reading
    Android exit reasons (labelled “engine process”), and broaden failure exit reasons beyond
    Java/native crash, ANR and initialization failure to include `EXCESSIVE_RESOURCE_USAGE`,
    `DEPENDENCY_DIED`, `UNKNOWN`, `OTHER`, fatal `SIGNALED` exits (excluding SIGKILL 9 and SIGTERM
    15), and non-zero `EXIT_SELF` exit codes. Normal user/package/freezer stops and low-memory
    kills remain excluded so closing a working clone does not raise false notices.
  - **still no upload, no new SDK, no new dangerous permissions.** Reports remain unencrypted
    app-private files, copied only when you tap Copy.
- **Connectivity UID fix for Discord on Android 16 (v1.1.6)** — the user's copied v1.1.5 report for
  **Discord** showed Cronet's `NetworkChangeNotifierAutoDetect` calling
  `ConnectivityManager.getNetworkInfo(Network)` → `getNetworkInfoForUid(network,
  Process.myUid(), false)`, which failed with `SecurityException: Requires one of the following
  permissions: android.permission.ACCESS_DOWNLOAD_MANAGER, android.permission.NETWORK_STACK,
  android.permission.MAINLINE_NETWORK_STACK.` VirtualApp hooks libcore so a guest sees its
  **virtual UID** from `Process.myUid()`, but the binder call reaches `system_server` under
  CalcVault's **real host UID**; Android 16's `ConnectivityService` rejects a mismatched UID unless
  the caller holds `NETWORK_STACK`. `ConnectivityStub` now rewrites guest virtual UIDs to the real
  host UID before calling `getNetworkInfoForUid` (UID argument index 1),
  `getActiveNetworkForUid` (index 0) and `getActiveNetworkInfoForUid` (index 0); real UIDs and
  other arguments are left untouched. `ReplaceUidMethodProxy` was also hardened against overloads
  where the target argument is missing or not an `Integer`. No new permission, SDK, JNI or native
  change is involved. This fix is based on the uploaded report and AOSP Android 16 sources; it
  has not yet been verified on a device. Only these three explicit-UID connectivity methods are
  hooked; normal public APIs that do not pass a guest UID rely on the engine's existing
  package-name rewriting.
- **Dynamic receiver flag fix on Android 14–16 (v1.1.7)** — the user's copied v1.1.6 report showed
  **Discord/Cronet** crashing in `ProxyChangeListener.start` with
  `SecurityException: One of RECEIVER_EXPORTED or RECEIVER_NOT_EXPORTED should be specified when a
  receiver isn't being registered exclusively for system broadcasts`. VirtualApp was rewriting the
  protected `android.intent.action.PROXY_CHANGE` broadcast to a `_VA_protected_*` action, so
  Android 16 no longer treated the legacy two-argument `registerReceiver()` call as a
  system-broadcast-only registration. `PROXY_CHANGE` is now passed through unchanged, and the
  `registerReceiver` / `registerReceiverWithFeature` proxies add `RECEIVER_NOT_EXPORTED` (or
  `RECEIVER_EXPORTED` when `RECEIVER_VISIBLE_TO_INSTANT_APPS` was requested) when a guest supplies
  no export flag for a non-system filter on Android 13+. Because clones and the host share
  CalcVault's UID, non-exported receivers still receive system and in-vault broadcasts. This also
  fixes the same crash class for every cloned app that dynamically registers custom-action
  receivers. No new permission or native change; not yet runtime-verified on a device.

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
- **No tracking, ads, analytics, remote crash reporting or accounts.** The calculator and vault
  code perform no network I/O.
- **Local cloned-app diagnostics only.** Crash, exit and launch-failure reports for cloned apps
  are stored in CalcVault's private app storage (`filesDir/guest-crashes/`, at most 8 reports of up
  to 48K chars, plus a small last-launch record and a dismissed marker in app-private
  SharedPreferences). They are never uploaded or sent anywhere; text is copied to the system
  clipboard only when you tap **Copy details** / **Copy reports** in the dialog or Settings.
  Reports can include device model, Android API/ABI, host version/process, guest
  package/process/thread, split paths, and exception/launch/ANR/native traces — review before
  pasting them into a public issue.
- **Manifest permissions** (needed only by the virtual space engine and apps cloned into it):
  - `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` — cloned apps run under CalcVault's
    UID and inherit its permissions, so network-using clones only work if the host declares these.
  - `WAKE_LOCK` — lets cloned apps hold wake locks through the engine.
  - `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` — the engine keeps its `:x` helper
    process in the foreground while hosting cloned apps.
  - `REORDER_TASKS` (v1.1.5) — normal install-time permission that lets the engine bring an
    existing virtual task to the front when a cloned app reopens its own task (Android 16 rejects
    `moveTaskToFront` without it; this fixes Clock's options-menu crash). The engine also skips or
    safely catches reorder calls, so denying it would not crash a clone.
  - AndroidX adds the signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.
  There are **no dangerous runtime permissions** and no runtime permission prompts.
- **Package visibility**: `<queries>` entries for `MAIN`/`LAUNCHER` and `MAIN`/`HOME` intents let
  the Manage Apps manager list launchable apps and let the Settings launcher card list installed
  home launchers; `QUERY_ALL_PACKAGES` is not requested. The launcher list, preferred launcher
  package and vault Home layout (hidden-from-Home cloned package names, chosen wallpaper and the
  Add-new-to-Home setting in `vault_launcher` preferences) stay on the device in app-private
  SharedPreferences, outside the encrypted vault.
- Backups and device transfer are disabled; vault data and cloned-app data never leave the app's
  private storage except as described below.
- System photo picker and Storage Access Framework are used for adding/opening vault content and
  picking APK files, so storage permissions are never requested.
- **What leaves the app:** files you explicitly open in another app (via a temporary read-only
  `FileProvider` URI), the APK file you choose to install into the virtual space, whatever cloned
  apps themselves send over the network, the launcher or system Home settings screen you explicitly
  open, and (only when you tap **Get Lawnchair**) the Lawnchair releases web page in your browser.
  Cloned-app diagnostic reports leave CalcVault only if you copy them and paste them somewhere
  yourself. The `<application>` element sets `android:largeHeap="true"` (a memory-limit flag, not a
  permission) so cloned apps that request a large heap can use it.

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
   opens to launcher-style **Home** immediately after setup.
2. **Later** — the app opens as a normal calculator. Type your PIN and press `=`. The vault opens
   on the **Home** screen: a full-screen wallpaper with a transparent five-icon dock (**Images**,
   **Settings**, **Manage Apps**, **Videos**, **Files** — dock labels are hidden), 4×4 pages for
   cloned apps, and a page indicator above the dock when there is more than one page. Swipe left
   or right on the workspace for more pages; swipe up anywhere on Home (workspace or dock) to open
   the translucent All Apps drawer and search; pull down past the top of the grid or press Back to
   close it.
3. **Home options and icon options** — long-press empty Home for the floating options panel with
   **Wallpapers**, **Home settings** (Add new cloned apps to Home, restore hidden icons, open
   launcher settings) and **Lock vault**. Long-press any icon on Home or in All Apps for **Open**,
   **Remove from Home** / **Add to Home** (cloned apps; this only hides/shows the shortcut) and
   **App info**.
4. **Locking** — press the lock button in a detail top bar, long-press empty Home and choose
   **Lock vault**, press Back on Home (Back in a detail screen returns to Home first, and in All
   Apps closes the drawer), or leave the app (including launching a cloned app or another
   launcher). The next time Calculator is shown, it is locked.
5. **Wrong PIN** — after 5 wrong PINs the keypad refuses PIN attempts for 30 seconds (persisted
   across restarts). Other calculations still work.
6. **Virtual space** — tap the **Manage Apps** icon in the middle of the dock (or in All Apps),
   then tap an app from the phone list to clone it (or **Install APK** to pick an APK file). Tap
   the cloned app on Home, in All Apps or in the Manage Apps manager to launch it. Use the trash
   icon on a cloned app to remove its virtual copy and data.
7. **Cloned-app diagnostics** — if a cloned app crashes, exits abnormally, fails to launch or is
   stopped by Android, CalcVault catches it while the vault is unlocked (it re-checks every
   2 seconds and on resume) and shows a **Cloned app stopped** or **Cloned app didn't open** dialog
   (Dismiss / Copy details). The same reports are under **Settings → Cloned-app diagnostics**
   (refreshed every 3 seconds), where you can inspect entries, **Copy reports**, or **Clear** them.
   Reports never leave the device unless you copy and share them.
8. **Home launcher** — in **Settings**, the Home launcher card lists launchers installed on your
   phone. Select one, tap **Open** to launch it, or tap **Default home settings** to choose your
   phone's default home app. If Lawnchair is not installed, tap **Get Lawnchair** to open its
   releases page in a browser; install it separately, then return to pick it here. CalcVault's
   built-in Home is a Compose launcher modeled on Lawnchair/Launcher3 inside the vault, not an
   Android system Home replacement.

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
  Images/Videos/Files. Cloned-app APKs and their data are stored unencrypted in CalcVault's
  private app storage (protected by normal Android app sandboxing, not by the vault PIN). The
  engine runs cloned apps in the same Linux UID as CalcVault, and the virtual space should not be
  treated as a secure sandbox for untrusted or malicious apps.
- **Local diagnostics are unencrypted app-private files.** Cloned-app crash/launch-failure
  reports, the last-launch record and the dismissed marker live in CalcVault's private storage
  outside the encrypted vault, like cloned-app data. They are never transmitted by CalcVault;
  copying puts the report on the system clipboard. Clear them with
  **Settings → Cloned-app diagnostics → Clear**.

### Honest limitations (read this)
- **Verification status: no device or emulator run by the maintainer.** Emulators were
  intentionally avoided because of low RAM and no physical device is attached, so builds are
  checked with compilation, JVM unit tests, and APK/manifest/signature inspection only.
  Real-device tests by the user confirmed that the v1.1.1 vault Home/Launcher/cloned-app-list UI
  rendered, that the v1.1.2 step-level snackbar exposed
  `SecurityException: Writable dex file '...'` at step `bind guest application`, and that cloning
  and launching **Clock** works on v1.1.3. The user also reported that **Discord** (cloned from
  the phone with base + split APKs, targetSdk 36, React Native/Cronet) cloned, launched, showed
  its main screen and then crashed on v1.1.3; v1.1.5's local diagnostics captured the crash from
  the user's device as a `SecurityException` at `ConnectivityManager.getNetworkInfoForUid` caused
  by the guest virtual UID not matching CalcVault's real host UID (see the v1.1.6 connectivity
  bullet above). v1.1.6 fixes that by rewriting guest UIDs to the host UID for the affected
  connectivity calls; this is based on the uploaded report and AOSP Android 16 sources but has
  not been re-tested on the device yet. The user also reported a Clock `moveTaskToFront`
  `SecurityException` (missing `REORDER_TASKS`) on Android 16; v1.1.5's fix is based on that
  stack trace and Android's documented permission requirement, but has not been re-tested on that
  device either. The user reported after v1.1.6 that almost every cloned app still failed and
  supplied the v1.1.6 Discord report whose Cronet stack trace is shown in the v1.1.7 notes;
  v1.1.7 addresses that Android 14–16 dynamic-receiver crash class but has **not yet been
  confirmed on the device**. v1.1.4's launcher-style Home, cloned-app crash diagnostics and
  `android:largeHeap="true"` change, v1.1.5's rebuilt launcher Home, task-reorder fix and expanded
  diagnostics, v1.1.6's launcher alignment and connectivity UID fix, v1.1.7's dynamic receiver
  fix, and v1.1.8's Lawnchair/Launcher3-style launcher rebuild have **not** been verified on a
  device by the maintainer; `largeHeap` is a compatibility mitigation for apps like Discord, not a
  confirmed Discord fix. Verification for v1.1.8 was: compilation, **78 passing JVM unit tests**
  across 10 classes (expression engine, PIN lockout, calculator helpers, vault crypto,
  `ClientTransactionHandler` API 28–36 binary signatures/proxy overrides, 13 launch diagnostics /
  task-id / split-metadata tests, 8 read-only cloned-APK staging tests, 9 crash-store tests, 9
  cloned-app failure-formatting/matching tests, and 11 launcher page/filter/prefs-model tests), a
  signed release build, `lintVitalRelease`, merged-manifest inspection (`versionCode=11`,
  `versionName=1.1.8`, unchanged permissions, `largeHeap=true`, `usesCleartextTraffic=true`),
  `zipalign` and `apksigner` verification. Other runtime behaviour (hidden-API bypass on Android
  15/16, foreground-service limits, guest icons, `FLAG_SECURE` handoff, external launcher
  launching, the rebuilt launcher Home and system-bar icons, the connectivity and receiver fixes
  on devices, and the Clock fix) likewise remains untested end-to-end by the maintainer. Please
  report device results via GitHub Issues.
- **Not a system-level app hider or a full launcher replacement.** Cloning an app does not hide or
  uninstall the copy on your phone, does not hide CalcVault itself beyond its `Calculator`
  label/icon, and does not stop Android recents or notifications from showing cloned apps. The
  original app on the phone stays installed and visible. The built-in Home screen (rebuilt in
  v1.1.8 in Lawnchair/Launcher3 style) is an original Compose launcher inside CalcVault, not an
  Android `HOME` activity: CalcVault cannot be selected as the phone's default launcher, and the
  built-in Home does not yet have drag-and-drop icon repositioning, folders, app widgets, icon
  packs or notification dots. The external-launcher card in Settings only detects and opens
  launchers installed separately; CalcVault does not bundle the Lawnchair app and cannot set
  another app as your default home without Android's Home settings screen. CalcVault also does
  not provide Google Play Store, Google Play services or Google account sign-in inside the
  virtual space.
- **Cloned apps may fail.** Engine limitations include: no dangerous runtime permissions granted
  (camera, microphone, location, contacts, storage, etc.), no per-app network blocking, no GMS
  installation, fake/fallback signatures on some Android versions, SELinux denials, scoped-storage
  quirks, Android 15+ foreground-service restrictions, and the host heap limit (raised by
  `largeHeap=true` in v1.1.4, but still finite). Apps with root/emulator/tamper checks, Play
  Integrity requirements or Google sign-in/purchases (for example parts of ChatGPT, Discord, or
  anything bought through Google Play) may refuse to run or crash. Since v1.1.4, uncaught Java
  exceptions in cloned-app stub processes are written by the engine to a local stack-trace report,
  and on Android 11+ (API 30+) CalcVault also reads Android's own process exit reasons for its
  stub processes (`:p0`, …) and the `:x` engine process. Since v1.1.5 it also records engine-side
  launch failures as `Kind: launch` reports and polls for unseen failures while the vault stays
  unlocked (every 2 seconds and on resume). Since v1.1.6, ConnectivityService calls that carry an
  explicit UID (`getNetworkInfoForUid`, `getActiveNetworkForUid`,
  `getActiveNetworkInfoForUid`) receive CalcVault's real host UID instead of the guest virtual UID
  (the Discord/Cronet Android 16 crash), and since v1.1.7 dynamic receivers without an explicit
  export flag get `RECEIVER_NOT_EXPORTED` and `PROXY_CHANGE` is no longer rewritten (the
  Cronet/dynamic-receiver crash class on Android 14–16). Failure exit reasons are Java/native crash, ANR,
  initialization failure, excessive resource usage, dependency died, unknown/other, fatal signals
  other than SIGKILL (9) and SIGTERM (15), and non-zero `EXIT_SELF` exit codes; normal
  user/package/freezer stops and low-memory kills are not treated as failures. Native/ANR traces
  are only present when Android records them; Android 10 and older have no exit-reason history;
  system exit reasons are matched to the last launched clone only approximately (within 5 seconds
  before through 24 hours after that launch), whereas Java/launch reports carry the guest package
  name (and launch reports include the host process and version). If a cloned app still fails,
  open an issue with device model/Android version/OEM, the affected app's package/version and what
  happened, the exact snackbar text if any, and the **Copy details** / **Copy reports** diagnostic
  text (review it first — it can contain app package names, paths and stack traces), plus
  `adb logcat` lines for `CalcVault`, `TransactionHandlerProxy`, `TransactionHandlerStub`,
  `HCallbackStub`, `VClientImpl`, `VirtualActivityStack`, `VActivityManager`, `VirtualCore`,
  `PackageParserCompat`, `HiddenApiBypass`, `ActivityTaskManager`, `AndroidRuntime` and
  `Background activity launch` around the launch if available.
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

### About Lawnchair

CalcVault does **not** include the Lawnchair app, and does not copy Lawnchair or AOSP Launcher3
code, resources, icons or assets. [Lawnchair](https://github.com/LawnchairLauncher/lawnchair)
(Apache-2.0) and AOSP Launcher3 are open-source references for how the built-in Home behaves; the
implementation in `HomeTab.kt` is original Compose code: a full-screen wallpaper, 4×4 workspace
pages, a transparent icon-only five-slot dock, a page indicator above the dock, a translucent All
Apps drawer with a pill search field, floating long-press Home options, a full-screen wallpaper
picker and white system-bar icons on Home. It is not an Android `HOME` activity and currently has
no drag-and-drop repositioning, folders or widgets.

The Settings Home launcher section only asks Android for apps that declare a `HOME` activity
(using the `<queries>` entry in the manifest), shows their own icons and labels, and starts the
package you choose when you tap **Open**. Lawnchair is a separate open-source project distributed
under its own license; install it from its own release channel if you want to use it as your
phone's launcher. The optional **Get Lawnchair** button opens
`https://github.com/LawnchairLauncher/lawnchair/releases/latest` in your browser.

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
  virtual/VirtualSpace.kt      # clone/install/list/launch/remove + guest icon/label loading + launch feedback
  virtual/Launchers.kt         # installed HOME-launcher discovery/launch + default-home settings
  virtual/ClonedAppDiagnostics.kt  # host-side crash/exit-reason collector, launch record, clipboard, clear
  virtual/ClonedAppFailures.kt # pure failure/exit-reason models, merging, report formatting, launch encoding
  ui/CalculatorScreen.kt       # calculator facade, PIN setup, history
  ui/vault/VaultScreen.kt      # launcher-home navigation shell, top bar, snackbar, dialogs, pickers, crash polling
  ui/vault/HomeTab.kt          # Lawnchair/Launcher3-style home (wallpapers, 4x4 pages, transparent 5-icon dock, All Apps/search pill, Home options, icon menus)
  ui/vault/LauncherModel.kt    # pure launcher layout/filter/prefs/wallpaper model (JVM-tested)
  ui/vault/LauncherPrefs.kt    # local hidden-from-Home, wallpaper and Add-new-to-Home preferences
  ui/vault/CrashDiagnosticsUi.kt   # cloned-app crash dialog + Settings diagnostics section
  ui/vault/LauncherSection.kt  # external-launcher picker card (Settings)
  ui/vault/VirtualSpaceTab.kt  # Manage Apps manager UI + controller (launch/install/uninstall)
  ui/vault/Viewers.kt          # encrypted image viewer + video player
  ui/vault/SettingsTab.kt      # settings, change PIN, stats, launcher, cloned-app diagnostics
  ui/theme/Theme.kt            # Material You + fallback palette
app/src/test/java/...          # engine, throttle, helper, vault, transaction-handler signature, launch-diagnostics,
                               # read-only cloned-APK, crash-store, cloned-app failure and launcher-model tests (78 JVM tests)
virtualapp/                    # patched VirtualApp library module (see its README.md)
  src/main/java/com/lody/virtual/helper/crash/GuestCrashStore.java  # bounded local crash + launch-failure report store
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

- More runtime verification of the virtual space on real devices (Android 13–16), including the
  v1.1.5 Clock task-reorder fix and expanded diagnostics, the v1.1.6 launcher alignment, the
  v1.1.7 dynamic receiver flag fix, the v1.1.8 Lawnchair/Launcher3-style launcher rebuild, and
  confirming on-device that the Connectivity UID rewrite and receiver fixes let Discord/Cronet
  and other cloned apps run (collecting fresh diagnostic reports for any app that still fails).
- Launcher features still to consider: drag-and-drop icon repositioning, folders, app widgets,
  icon pack support and notification dots.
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
