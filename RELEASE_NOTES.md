# CalcVault v1.1.9 — real bundled Lawnchair guest Home, vault shortcuts, expanded normal permissions

v1.1.9 replaces the recreated Compose Home with the **real, official Lawnchair launcher** bundled
inside CalcVault and run as a guest app in the virtual space. It also adds six synthetic vault
shortcuts to the guest launcher, virtualizes the hidden `LauncherApps` / `UserManager` /
`AppWidgetManager` services that Lawnchair calls, and expands the host manifest with the
**normal install-time** permissions cloned apps and the guest launcher need (no dangerous runtime
or special permissions were added). The v1.1.7 dynamic-receiver fix for Android 14–16 remains
included.

> **Reality check before installing.** v1.1.9 was checked locally with compilation, **73 passing
> JVM unit tests**, `lintVitalRelease`, a signed release build, and APK/manifest/asset/signature
> inspection only — **no device or emulator run was performed by the maintainer**. The bundled
> Lawnchair guest launch, the hidden-API stubs, the synthetic shortcut round-trip, icon/label
> loading, permission-denial behavior and guest task/recents behavior have **not** been verified
> on a phone. If Lawnchair or a cloned app misbehaves, please open a GitHub issue with the copied
> diagnostic report — see “If a cloned app still fails” below.

## What changed

### Real official Lawnchair replaces the Compose Home recreation

- **Bundled APK (unmodified).** `app/src/main/assets/lawnchair-v15.apk` is the official Lawnchair
  v15.0.0-beta3.0 release APK:
  - package `app.lawnchair`, versionCode `1500020300`, versionName `15.Beta 3`
  - size `17,314,003` bytes
  - SHA-256 `d4200d0985169fd79ba1bd225d653f2a2fe7b50aa07cb0d05ca64c7623f86059`
  - upstream source tag `v15.0.0-beta3.0`, commit `505dbc40e6154c05158b5d0271c45f6a885a411b`,
    upstream release id `310689471`
  - Apache License 2.0: upstream `LICENSE.txt` is bundled verbatim beside the APK, plus
    `NOTICE.txt` and `SHA256SUMS.txt` with attribution, hash and non-affiliation notice.
- **Install and launch flow.** Entering vault Home copies the asset to private
  `filesDir/lawnchair/`, verifies its size and SHA-256, installs it into the virtual space with
  `UPDATE_IF_EXIST`, skips reinstalling when version `1500020300` is already installed, and
  launches `app.lawnchair.LawnchairLauncher` with an explicit MAIN/HOME intent. The copy/install
  path is serialized with a `Mutex`; integrity failures stop before install.
- **Locking.** Launching Lawnchair stops `MainActivity`, whose `onStop` locks the vault. The guest
  launcher therefore opens while CalcVault is locked. Launching the guest is intentionally not
  treated as an external-picker/viewer flow.
- **Fallback Home UI.** `HomeTab.kt` is now a compact host screen that auto-launches bundled
  Lawnchair with progress, shows the install/version state, surfaces failures with a **Retry
  Lawnchair** button, and keeps direct fallback buttons for every vault tab (Images, Videos,
  Files, Manage Apps, Settings) plus Lock vault. The old Compose launcher recreation
  (wallpapers, workspace pages, dock, All Apps, long-press menus) was removed, along with
  `LauncherModel.kt`, `LauncherPrefs.kt` and `LauncherModelTest.kt`.
- **Bundled-app guards.** `app.lawnchair` is excluded from Manage Apps' installed/phone lists
  and cannot be cloned from the phone, installed over via APK picker, or uninstalled. Its icon
  cache entry is cleared after install.
- **Settings.** `LauncherSection` now shows the bundled Lawnchair version, package, Apache-2.0
  status, SHA-256 and virtual-space install state, with **Open Lawnchair** and **System Home
  settings**. The old external-launcher picker and **Get Lawnchair** browser link were removed;
  `Launchers.kt` now only opens Android's system Home settings screen.

### Synthetic vault shortcuts in the guest launcher

- **Six private trampoline activities** under `io.github.maltsoup.calcvault.shortcuts.*`:
  `ImagesActivity`, `VideosActivity`, `FilesActivity`, `AppsActivity`, `SettingsActivity`,
  `CalculatorActivity`. Each is `exported="false"`, `noHistory="true"`,
  `excludeFromRecents="true"`, uses the transparent `Theme.CalcVault.Shortcut` theme, has no
  intent filter, and carries `io.github.maltsoup.calcvault.VAULT_TARGET` meta-data. Each starts
  `MainActivity` with `FLAG_ACTIVITY_NEW_TASK | CLEAR_TOP | SINGLE_TOP` and the target extra,
  then finishes silently.
- **Adaptive launcher icons** (`@mipmap/ic_shortcut_images|videos|files|apps|settings`, plus
  `@mipmap/ic_launcher` for Calculator) and labels **Images**, **Videos**, **Files**,
  **Manage Apps**, **Settings**, **Calculator**.
- **Routing.** `MainActivity` is now `launchMode="singleTop"` and handles `onNewIntent`. A pure
  `VaultTarget` enum maps wire names `images`, `videos`, `files`, `apps`, `settings`, `lock` and
  defines `io.github.maltsoup.calcvault.extra.VAULT_TARGET` (read then removed from the intent).
  Tab targets stay pending while CalcVault is locked and are applied after PIN unlock; a target
  arriving while unlocked jumps to that tab. The `lock` target locks the vault and increments a
  calculator reset token. Pending target and reset token are persisted in
  `onSaveInstanceState`.
- **Calculator reset.** `CalculatorScreen` accepts `resetToken`; a changed token clears the
  expression and `justEvaluated` state after unlock while rotation keeps the current input.
- **Vault shell.** `VaultScreen` initializes its selected tab/Home state from a pending target,
  handles later targets, keeps the 2-second + on-resume crash polling, `ClonedCrashDialog` and
  Back semantics, always shows the normal Material background/insets and top bar (title “Home”
  on the home screen), and removed the old Home-only transparent scaffold/status-bar overrides.

### Virtual-space engine hardening for the hidden APIs Lawnchair calls

- **`DefaultMethodProxy.java` (new).** Type-aware fallback for unhooked AIDL methods: void →
  `null`, primitives → zero/false, arrays → empty arrays, `ParceledListSlice` → empty slice,
  `List`/`Map`/`Set` → mutable empty collections, objects → `null`; handles `Object.equals`
  (identity), `hashCode` and `toString`. It never forwards to the wrapped host binder.
- **`MethodInvocationStub.java`.** Optional fallback proxy consulted only when no explicit
  method-name proxy matches; null/empty-safe argument logging; fallback accessors.
- **`ILauncherApps.java`.** `Stub.asInterface` marked `@MethodParams({IBinder.class})` so the
  engine can install `LauncherAppsStub` via `BinderInvocationProxy`.
- **`LauncherAppsStub.java` (rewritten).** Never calls the host service. Lists cloned guest apps
  with a MAIN/LAUNCHER activity (excluding `app.lawnchair` and the host package) plus host
  synthetic vault shortcuts discovered from `VAULT_TARGET` manifest meta-data; never lists normal
  phone apps. API 26–30 returns `ParceledListSlice<ResolveInfo>` / `ActivityInfo`; API 31+ returns
  `ParceledListSlice<LauncherActivityInfoInternal>` / `LauncherActivityInfoInternal`, building
  hidden objects reflectively (including the API 36 4-arg constructor and API 35 3-arg
  `IncrementalStatesInfo`). Handles `getLauncherActivities`, `resolveActivity` /
  `resolveLauncherActivityInternal`, `startActivityAsUser`, `showAppDetailsAsUser`,
  `isPackageEnabled`, `isActivityEnabled`, `getApplicationInfo`, listener add/remove no-ops,
  shortcut methods, `getUserProfiles`, `getLauncherUserInfo`,
  `getPreInstalledSystemPackages`, and falls back to `DefaultMethodProxy`. Host synthetic
  shortcut components launch through the host context; guest components launch through
  `VActivityManager.startActivity(intent, 0)`.
- **`UserManagerStub.java` (rewritten).** Presents one virtualized primary system user (id 0,
  “Admin”, serial 0, full/admin/system/initialized/main flags, `android.os.usertype.full.SYSTEM`)
  with `{0}` profile ids, empty restrictions bundles, default `UserProperties`, type-aware list /
  primitive results, `isUserOfType(system)` true, and no-op mutation/listener calls. Uses
  reflective `UserInfo` constructors (5-arg on Android 12+, 4-arg fallback, 3-arg older) and a
  `DefaultMethodProxy` fallback.
- **`AppWidgetManagerStub.java` (rewritten).** Returns empty `ParceledListSlice` provider lists,
  empty `int[]` widget ids, empty `Bundle` options, null views/info/intent senders, false
  booleans, and relies on `DefaultMethodProxy` for all other AIDL 26–36 methods, so void methods
  return `null` instead of `0`.
- **Unit-test coverage for the new stubs is indirect only** (they compile in `:virtualapp`, and
  app-side manifest/asset/routing checks are JVM-tested); the hidden-API behavior itself is
  untested at runtime.

### Expanded normal install-time permissions (manifest)

v1.1.9 adds the install-time **normal** permissions that system services check against CalcVault's
UID when called by cloned apps or the guest launcher, matching the reference app's broader clone
compatibility set without adding dangerous runtime/special permissions:

`VIBRATE`, `MODIFY_AUDIO_SETTINGS`, `CHANGE_NETWORK_STATE`, `CHANGE_WIFI_STATE`,
`CHANGE_WIFI_MULTICAST_STATE`, `ACCESS_LOCATION_EXTRA_COMMANDS`, `ACCESS_NOTIFICATION_POLICY`,
`DISABLE_KEYGUARD`, `BROADCAST_STICKY`, `EXPAND_STATUS_BAR`, `GET_PACKAGE_SIZE`, `GET_TASKS`,
`KILL_BACKGROUND_PROCESSES`, `READ_BASIC_PHONE_STATE`, `MANAGE_OWN_CALLS`,
`READ_INSTALL_SESSIONS`, `REQUEST_DELETE_PACKAGES`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`,
`RUN_USER_INITIATED_JOBS`, `REQUEST_PASSWORD_COMPLEXITY`, `SET_WALLPAPER`, `SET_WALLPAPER_HINTS`,
`READ_SYNC_SETTINGS`, `WRITE_SYNC_SETTINGS`, `READ_SYNC_STATS`,
`com.android.alarm.permission.SET_ALARM`, `USE_FINGERPRINT`, `USE_BIOMETRIC`, plus
`BLUETOOTH` and `BLUETOOTH_ADMIN` capped at `maxSdkVersion="30"`.

Already present: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`,
`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `REORDER_TASKS`. `largeHeap="true"` and
`usesCleartextTraffic="true"` are retained as manifest flags.

`ManifestPermissionsTest` locks this down: it requires all v1.1.9 normal permissions, requires
legacy Bluetooth to stay capped at API 30, and forbids `CAMERA`, `RECORD_AUDIO`, fine/coarse
location, contacts/calendar, phone/SMS, media/storage, `POST_NOTIFICATIONS`, Bluetooth runtime
permissions, `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`, `MANAGE_EXTERNAL_STORAGE`,
`WRITE_SETTINGS` and `SCHEDULE_EXACT_ALARM`. No runtime permission prompts were added.

### Docs, privacy and license updates

- README, PRIVACY, SECURITY, NOTICE and `virtualapp/README.md` now describe the real bundled
  Lawnchair guest Home, its Apache-2.0 license/NOTICE/hash, the synthetic vault shortcuts, the
  expanded normal permissions, cleartext HTTP, largeHeap, the encryption boundary (bundled
  Lawnchair APK copy, its virtual-space data, cloned apps and local diagnostics stay unencrypted
  in app-private storage), local-only diagnostics, the launcher's limited scope (guest sees only
  cloned apps + six vault shortcuts, never phone apps) and recents/task caveats.
- Lawnchair is an independent project and is **not affiliated** with CalcVault. The bundled APK
  is the unmodified official release; CalcVault's original calculator UI/vault code remains
  original and does not copy Google Calculator or reference-app assets.

## Verification

- **JVM tests:** 73 passing, 0 failed, 0 skipped, across 11 classes:
  `BundledLauncherTest` (3: bundled APK size/SHA-256/archive, license/NOTICE/SHA256SUMS, private
  shortcut manifest declarations and resources, stable target wire names), `ManifestPermissionsTest`
  (3), `ClientTransactionHandlerSignaturesTest` (4), `ClonedApkFilesTest` (8),
  `ClonedAppFailuresTest` (9), `GuestCrashStoreTest` (9), `LaunchDiagnosticsTest` (13),
  `CalculatorEngineTest` (11), `CalculatorHelpersTest` (3), `PinThrottleTest` (5),
  `VaultCryptoTest` (5).
- **Build:** `./gradlew --no-daemon --max-workers=2 testDebugUnitTest lintVitalRelease
  assembleRelease` succeeded.
- **Release APK:** `app/build/outputs/apk/release/app-release.apk`
  - size `25,660,310` bytes
  - SHA-256 `48b0fc9bdb7bcb6ede887c6bb4a684c55ff3ee845959e0f203966417b094a2c7`
  - versionCode `12`, versionName `1.1.9`, minSdk 26, targetSdk/compileSdk 35
  - signed with the CalcVault release key, certificate SHA-256
    `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427`
    (RSA 4096, APK Signature Scheme v2; `apksigner verify` passed)
  - `zipalign -c -v 4` passed
  - APK contains `assets/lawnchair-v15.apk` with SHA-256
    `d4200d0985169fd79ba1bd225d653f2a2fe7b50aa07cb0d05ca64c7623f86059` (byte-identical to the
    official asset), plus `assets/LICENSE.txt`, `assets/NOTICE.txt` and
    `assets/SHA256SUMS.txt`.
  - Merged-manifest inspection: `versionCode=12`, `versionName=1.1.9`, `largeHeap=true`,
    `usesCleartextTraffic=true`, `MainActivity` `exported=true` + `launchMode=singleTop`, six
    `io.github.maltsoup.calcvault.shortcuts.*` activities with `exported=false`, `noHistory=true`,
    `excludeFromRecents=true` and `VAULT_TARGET` meta-data; expanded normal permissions present
    and no dangerous runtime/special permissions; `BLUETOOTH`/`BLUETOOTH_ADMIN` `maxSdkVersion=30`.

## Still untested on a device (please report)

- Actual launch of `app.lawnchair.LawnchairLauncher` as a virtual-space guest, including guest
  process startup, provider initialization and native-library loading.
- Hidden-API behavior of `LauncherAppsStub`, `UserManagerStub`, `AppWidgetManagerStub` and
  `DefaultMethodProxy` on Android 8–16; reflective construction of `LauncherActivityInfoInternal`,
  `IncrementalStatesInfo`, `LauncherUserInfo`, `UserProperties` and 5-arg `UserInfo`; guest
  icon/label loading and circular-icon treatment.
- Tapping synthetic vault shortcuts from Lawnchair, host trampoline → `singleTop` `MainActivity`
  routing, PIN-gated target opening, and Calculator expression reset.
- Denied permissions inside Lawnchair (it declares contacts, usage access, `QUERY_ALL_PACKAGES`,
  `WRITE_SECURE_SETTINGS`, `BIND_APPWIDGET`, media, `MANAGE_USERS`,
  `INTERACT_ACROSS_USERS*`, etc., which CalcVault does not hold); widgets, badges, search,
  recents integration and other permission-dependent features may fail or degrade.
- Recents/task visibility of the guest launcher and cloned apps; `FLAG_SECURE` applies to the
  host unlocked vault only, not to guest tasks.
- Previously added connectivity-UID and dynamic-receiver fixes on real devices.

## Permissions and manifest summary

- Added normal install-time permissions only (list above); no runtime permission prompts.
- Still absent: camera, microphone, location data, contacts, calendar, phone state, SMS/call log,
  media/storage, `POST_NOTIFICATIONS`, Android 12+ Bluetooth runtime permissions,
  `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`, `MANAGE_EXTERNAL_STORAGE`, `WRITE_SETTINGS`,
  `SCHEDULE_EXACT_ALARM` and similar runtime/special permissions.
- `largeHeap="true"`, `usesCleartextTraffic="true"`, and AndroidX's signature-level
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` remain.

## v1.1.7 receiver fix included

The Android 14–16 dynamic broadcast receiver fix remains in this release: `PROXY_CHANGE` is no
longer rewritten, and non-system `registerReceiver`/`registerReceiverWithFeature` calls without
an export flag receive `RECEIVER_NOT_EXPORTED` (or `RECEIVER_EXPORTED` when
`RECEIVER_VISIBLE_TO_INSTANT_APPS` was requested).

## Install

1. Download `app-release.apk` and `SHA256SUMS.txt` from this release.
2. Verify: `sha256sum -c SHA256SUMS.txt`
3. Verify signer: `apksigner verify --print-certs app-release.apk` (certificate SHA-256 must match
   `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427`).
4. Install and open Calculator. Existing vault data and cloned-app data are retained; on first
   Home entry CalcVault installs the bundled Lawnchair copy (about 17 MB asset copied into
   private storage, so first run needs a little free space and time).

## If a cloned app or Lawnchair still fails

Open a GitHub issue with device model/Android version/OEM, the affected package/version, what
happened, the exact snackbar/dialog text, and **Copy details** / **Copy reports** from the
diagnostic dialog or **Settings → Cloned-app diagnostics** (review it first — it can contain
package names, paths and stack traces). Also useful: `adb logcat` lines for `CalcVault`,
`LauncherAppsStub`, `UserManagerStub`, `AppWidgetManagerStub`, `VirtualCore`, `VActivityManager`,
`AndroidRuntime` and `ActivityTaskManager` around the attempt. Reports stay local and are never
uploaded by CalcVault.
