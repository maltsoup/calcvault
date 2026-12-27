# CalcVault v1.1.2 — cloned-app launch diagnostics and NullPointerException hardening

Follow-up to v1.1.1 focused on cloned apps failing to start. On a real device running v1.1.1, the
Home page, vault counts, cloned-app grid and Launcher card (detecting Lawnchair as the default
home) rendered correctly, and Clock appeared as a cloned app, but tapping Clock showed the snackbar
`The cloned app could not be prepared: NullPointerException`. v1.1.2 hardens the launch-preparation
code paths that could throw that NPE, fixes cloned split-APK metadata handling, and replaces the
opaque exception-class snackbar with a step-labelled reason so any remaining failure can be
pinpointed from the message itself.

> **Reality check before installing.** This release was built and checked locally with compilation,
> JVM unit tests and APK/manifest inspection only — **no device or emulator run was performed by
> the maintainer** (emulators were intentionally avoided due to low RAM and no device is attached).
> The v1.1.1 Home/Launcher/cloned-app-list UI was confirmed by a user's real-device test, but the
> v1.1.2 launch fixes themselves have **not** been verified at runtime on a device yet. If Clock or
> another cloned app still fails, the new snackbar text and logcat lines (see the end of these
> notes) will show the exact step and exception.

## What's new

### Step-level launch diagnostics
- **Readable failure messages.** `LaunchDiagnostics.formatPrepareFailure(step, cause)` now formats
  preparation failures as
  `The cloned app could not be prepared at step '<step>': <SimpleName>: <detail>` (single line,
  bounded to 260 characters; detail to 180). Guest crashes while the framework opens the activity
  are reported as `The cloned app crashed while opening: ...` instead of only an exception class
  name.
- **Every launch-prepare phase is labelled.** `TransactionHandlerProxy.prepareLaunchActivity` wraps
  each phase in its own step: `read launch record`, `parse launch intent`,
  `resolve activity application info`, `attach launch callback`, `register process`,
  `bind guest application`, `resolve task id`, `apply launch record`, and `register activity`.
  The full stack trace is logged at the failing step, and the failure notification is itself
  guarded so reporting cannot crash the guest.
- **Server-side context.** `VActivityManagerService.onActivityCreated` wraps runtime errors with the
  component name so a failure while registering the activity includes which activity failed.
- **Legacy launch path covered too.** The API 26/27 `HCallbackStub` path reports failures as
  `legacy launch` and guards null service records/launch records.

### NullPointerException hardening on the cloned-app launch path
- **Task-id lookup no longer unboxes null.** v1.1.1 did
  `int taskId = IActivityManager.getTaskForActivity.call(...)`; `RefMethod.call` returns `null`
  when reflection fails (for example hidden-API access) and unboxing that throws
  `NullPointerException` with no message. v1.1.2 uses
  `VClientImpl.resolveCurrentTaskId(token)` with `callWithException`, null handling and a
  framework-compatible `-1` fallback for unknown task tokens.
- **Null-safe task affinity.** `ComponentUtils.getTaskAffinity(info)` no longer dereferences
  `ActivityInfo.applicationInfo` blindly. It falls back to the application affinity and then to the
  package name (matching the original default), and returns an empty string only if no name exists.
- **Missing `ActivityInfo.applicationInfo` recovered.** If a guest `ActivityInfo` arrives without
  its `ApplicationInfo`, `TransactionHandlerProxy` resolves it from the guest package manager before
  binding; if it still cannot be resolved, launch is aborted with a clear snackbar instead of an NPE.
- **Guest bind hardened.** `VClientImpl.bindApplicationNoCheck` now checks package name, virtual
  device info, main thread, installed-app record, `ApplicationInfo`, package context, code-cache
  directory, `LoadedApk` info, class loader and created `Application` instance; on failure it clears
  the partially-bound state and reports the failing step. The bind lock is always released in a
  `finally` block and is released before `Application.onCreate()` so guest code that blocks on
  another thread cannot deadlock. The background bind path catches and logs failures instead of
  leaking an uncaught exception.
- **Removed the bogus `splitNames = new String[1]` workaround.** In v1.1.1, if `splitNames` was null
  the engine wrote a one-element array of nulls into the guest's `LoadedApk` `ApplicationInfo`.
  That left split metadata internally inconsistent and could crash modern framework resource/class
  loader setup; it is gone.
- **Additional guards** on `getDeviceInfo`, `getCurrentPackage`, `getCurrentApplicationInfo`,
  `getLoadedApk`, `getClassLoader`, provider-record wrapping, Settings provider cache clearing,
  content-provider client acquisition, receiver dispatch, I/O redirection, `VirtualRuntime.setupRuntime`,
  `ActivityStack` recent-task/task-lookup/start paths, `TaskRecord.getAppTaskInfo`,
  `VActivityManagerService.processRestarted`/`getProcessName`, `StubActivity`, `StubActivityRecord`
  and `ActivityManagerStub` recent/running task hooks.

### Cloned split-APK metadata validation and normalization
- **New `SplitApkMetadata` rules (pure Java, unit-tested).**
  `validateForInstall(names, paths)` rejects inconsistent install metadata before files are copied:
  empty/null names with paths (or vice versa), mismatched counts, empty/reserved (`base`),
  duplicate, `..` or path-separator split names, and missing split paths.
  `normalize(names, paths, loaderNames, isolatedRequested, hasDeps)` either returns copied,
  complete split arrays or safely degrades to a base-only package instead of leaving partial
  metadata that crashes `LoadedApk`.
- **Isolated split loading only when complete.** `ApplicationInfo` keeps
  `PRIVATE_FLAG_ISOLATED_SPLIT_LOADING`/`splitDependencies` only when the dependency graph exists,
  split names are sorted, and every split has a class-loader name; otherwise the isolated flag and
  stale `splitDependencies` are cleared and the safe non-isolated code path is used.
- **Applied to every generated `ApplicationInfo`.** `PackageParserEx.initApplicationInfoBase` runs
  the normalization before the framework sees the app, logs ignored inconsistent metadata, and
  `VAppManagerService.installPackage` keeps the cached package's `splitCodePaths` aligned with the
  private copies under `appDir`. Install validates split names/paths and checks each source split
  exists before copying.
- **Phone cloning split files.** `VirtualSpace` maps split APKs to readable `.apk` names derived from
  manifest split names (deduplicated, path-separator/`..`/reserved names rejected), verifies every
  split file exists before installing, and installs clones from a temporary cluster directory with
  `base.apk` plus split files. Picking a single APK from the file picker remains base-APK only
  (split bundles are not supported there).
- **Shared-library list cleanup.** `VPackageManager` wraps `getSharedLibraries` in a safe lookup and
  appends the Apache legacy and `android.test.base` jars only when missing (no duplicates),
  via the new pure-Java `SharedLibraries` helper.

### Tests
- **New `LaunchDiagnosticsTest`** (13 JVM tests) covers failure-string formatting, nested cause
  details, single-line/260-char truncation, unknown step/null throwable, task-id null fallback,
  task-affinity fallback without `ApplicationInfo`, shared-library deduplication, monolithic and
  invalid split install metadata, base-only degradation, consistent non-isolated splits, isolated
  loading only with complete metadata, and unsorted split names disabling isolated loading.
- **Full suite: 41/41 JVM unit tests pass** (28 previous + 13 new).

## Permissions and manifest changes

- **No new Android permissions.** The permission set is unchanged from v1.1.1: `INTERNET`,
  `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_DATA_SYNC` (plus AndroidX's signature-level
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`).
- `<queries>` is unchanged (`MAIN`/`LAUNCHER` and `MAIN`/`HOME`); `QUERY_ALL_PACKAGES` is still not
  requested.
- No changes to the calculator, vault encryption, PIN/lockout, `FLAG_SECURE`, auto-lock, Home page
  or Launcher picker behavior. Cleartext HTTP remains allowed only so cloned apps can use plain HTTP;
  CalcVault's calculator/vault code still performs no network I/O.

## Google Play / GMS note

CalcVault still cannot provide Google Play Store, Google sign-in, license checks or in-app
purchases inside the virtual space. Those depend on proprietary Google Play services / Play Store
components and privileged or signature-level integration that an ordinary Apache-2.0 app cannot
legitimately bundle or fake. Cloned apps that require Google account sign-in or Play Integrity may
refuse to run or show errors.

## Verification

| | |
|---|---|
| Package | `io.github.maltsoup.calcvault` |
| Version | `1.1.2` (versionCode 5) |
| Min / target SDK | 26 / 35 |
| Label | `Calculator` |
| APK size | 13,976,110 bytes (~13.33 MiB; minification/resource shrinking still disabled for VirtualApp reflection) |
| APK SHA-256 | `780748f45da9bda69e2e5a9855532cf6902c10333cfc870ee288dea610c31164` |
| Signer certificate SHA-256 | `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427` (same as v1.0.0–v1.1.1) |
| Signer | `CN=CalcVault, OU=Open Source, O=CalcVault, L=Internet, ST=Internet, C=US` (RSA 4096; APK Signature Scheme v2) |
| Native libraries | unchanged from v1.1.1 (no JNI changes): `libva++.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64`, NDK r27d, stripped, 16 KB page aligned |
| Checks | 41/41 JVM unit tests pass (13 new `LaunchDiagnosticsTest` tests); `testDebugUnitTest assembleRelease` succeeds; `apksigner verify` passes (v2, 1 signer, expected certificate); `zipalign -c -P 16 4` passes; merged manifest inspected (`versionCode=5`, `versionName=1.1.2`, same permissions, `MAIN`/`LAUNCHER` + `MAIN`/`HOME` queries) |
| Not verified | **No on-device or emulator runtime test was performed by the maintainer for v1.1.2**: cloned-app launch for Clock and other apps, split-APK cloning, new snackbar text on a device, guest icons/labels, `FLAG_SECURE` handoff and Android 13–16 behavior remain to be confirmed at runtime. The v1.1.1 Home/Launcher/clone-list UI was confirmed on a user device, where launching Clock failed with the NPE snackbar this release targets |

- **Build environment:** compilation, JVM tests, APK/manifest/signature inspection only. Please
  report device results and crashes via GitHub Issues.

## Upgrading

- Install directly over v1.1.0/v1.1.1 (same signing key); existing vault data, cloned apps and PIN
  remain valid. If Clock or another cloned app was installed under v1.1.1, its stored package record
  is re-normalized when the engine scans apps on startup; if it still fails, remove the clone and
  clone it again from the phone so split metadata is rebuilt from the current install.
- The preferred launcher remains in app-private SharedPreferences (`calcvault_prefs`); nothing new
  is stored outside the encrypted vault.

## Known limitations

- The v1.1.2 launch hardening and split metadata changes are not device-verified yet; see the
  reality check above.
- **No Google Play Store / GMS / Google account sign-in / purchases.** Apps needing Play services,
  Play Integrity or device attestation may crash, show errors or fail to open for reasons outside
  CalcVault's control (the cloned app itself may not support running without GMS).
- **Not encrypted by the vault PIN:** cloned-app APKs and their data live unencrypted in CalcVault's
  private storage (normal Android app sandbox, same UID as CalcVault). Vault files remain
  AES-256-GCM encrypted.
- **Not a hardened sandbox or system app hider:** cloned apps run with CalcVault's UID and
  permissions; there is no per-app network blocking; no dangerous runtime permissions (camera,
  microphone, location, contacts, storage, etc.) are granted.
- **Launcher limitations:** the built-in Home page is a vault dashboard, not an Android launcher
  replacement. CalcVault cannot programmatically make another app your default home; use the
  **Default home settings** button and pick it in Android's UI. Some OEM skins may not expose a
  handler for `ACTION_HOME_SETTINGS` (the app falls back to the main Settings screen or reports that
  it could not open it). Lawnchair must be installed separately.
- PIN only (no biometrics), no encrypted backup/export/import, no PIN recovery. Forgetting the PIN
  loses vault contents; cloned-app data can be removed by clearing app data or uninstalling.
- Flash storage does not guarantee physical erasure of deleted ciphertext or deleted cloned-app
  data.
- Not affiliated with Google, Lawnchair, or any “Calculator Vault” app.

## If a cloned app still fails after v1.1.2

Please open a GitHub issue with:
- phone model, Android version and OEM/ROM build (for example from **Settings → About phone**);
- whether Clock is the built-in system Clock or an installed app, and its package name/version if
  known (built-in clocks are often split/isolated-split APKs);
- the exact new snackbar text (it now names the failing step and exception detail);
- whether a simple non-system app also fails when cloned from the phone, and the install result;
- `adb logcat` lines captured while launching, filtered for `CalcVault`,
  `TransactionHandlerProxy`, `TransactionHandlerStub`, `VClientImpl`, `VirtualActivityStack`,
  `VActivityManager`, `VirtualCore`, `PackageParserCompat`, `HiddenApiBypass`,
  `ActivityTaskManager`, `AndroidRuntime`, `TransactionExecutor` and `TrustManagerFactory`.

## License and attribution

CalcVault is Apache-2.0. The virtual-space engine is a modified copy of the `lib` module of
[ISEKHON/VirtualApp](https://github.com/ISEKHON/VirtualApp) (based on asLody/VirtualApp and
distributed by the fork under Apache-2.0; license copy in `virtualapp/LICENSE-APACHE-2.0`). The
original asLody/VirtualApp repository does not contain a LICENSE file, so its upstream licensing is
historically ambiguous; CalcVault relies on the fork's Apache-2.0 grant and documents this
provenance in `NOTICE` and `virtualapp/README.md`. The expanded `ClientTransactionHandler` stub
and mirror/stub classes carry AOSP Apache-2.0 provenance.

The bundled engine and native `libva++.so` also include components under other licenses: Cydia
Substrate hook code (LGPL-3.0-or-later; license copy in `virtualapp/licenses/LGPL-3.0.txt`), MIT
components (And64InlineHook, fake_dlfcn, FreeReflection), fbjni (BSD-style per its bundled source
headers; current upstream Apache-2.0), Epic (Apache-2.0), HiddenApiBypass (Apache-2.0), relinker
(Apache-2.0), and `me.weishu.exposed` artifacts from `android-hacker/exposed` (no LICENSE file in
that repository; related VirtualXposed is GPL-3.0; Xposed module loading is disabled). Lawnchair
is not bundled; it is a separate app under its own license. See [NOTICE](NOTICE) for details.
