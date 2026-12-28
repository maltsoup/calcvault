# CalcVault v1.1.3 — read-only cloned APKs (fixes Android 14+ "Writable dex file" launch failure)

Follow-up to v1.1.2's launch diagnostics. The step-labelled snackbar from v1.1.2 pinpointed the
cloned-app failure on a user's real device:

> `The cloned app could not be prepared at step 'bind guest application': SecurityException: Writable dex file '/data/user/0/io.github.maltsoup.calcvault/virtual/data/app/com.google.android.deskclock/base.apk' is not allowed.`

Android 14+ (API 34+) refuses to load dex code from an APK file that the calling app can write
to. The engine copied each cloned app's base and split APKs into its private storage
(`virtual/data/app/<package>/`) and then chmod-ed `base.apk` to `755` — owner-writable — so ART
rejected it during class-loader setup when binding Clock. v1.1.3 stores cloned APKs read-only,
replaces them atomically on updates, and heals existing clones.

> **Reality check before installing.** This release was built and checked locally with compilation,
> JVM unit tests and APK/manifest inspection only — **no device or emulator run was performed by
> the maintainer** (emulators were intentionally avoided due to low RAM and no device is attached).
> The v1.1.1 Home/Launcher/cloned-app-list UI and the v1.1.2 step-level error snackbar were
> confirmed by the user's real-device tests, but the v1.1.3 read-only APK fix has **not** been
> verified at runtime on a device yet. If Clock or another cloned app still fails, the snackbar
> will still name the failing step and exception detail (see the end of these notes).

## Root cause from the v1.1.2 device test

- v1.1.1 failed earlier with an opaque `NullPointerException` (the task-id reflection/resource
  preparation issues hardened in v1.1.2). v1.1.2's diagnostics let the launch progress further and
  exposed the next barrier at step `bind guest application`.
- `VAppManagerService.installPackage` copied the base APK to
  `virtual/data/app/<package>/base.apk` and then called `chmodPackageDictionary(packageFile)`,
  which set that APK to mode `755` (readable/executable **and writable** by CalcVault).
- On Android 14+, `dalvik.system.DexFile` / `PathClassLoader` throws
  `SecurityException: Writable dex file '<path>' is not allowed.` when the dex container is
  writable by the app. The file's location inside the app's private data directory is not enough;
  the file itself must not be writable.

## What's new in v1.1.3

### Read-only cloned APK storage
- **New pure-Java helper `ClonedApkFiles`** (JVM-tested): checks/enforces read-only permissions,
  copies a source APK into a read-only staging file (`.apk-stage-*.tmp`) in the destination
  directory, and moves it into place with rename(2). Rename checks write permission on the
  directory, not the replaced file, so a read-only `base.apk` or split APK can still be replaced
  when re-cloning or updating an app. Cross-checks read-only state after staging and after replace.
- **Install/update is staged and atomic per file set.** `VAppManagerService.installPackage` first
  collects and validates every base/split source file, copies all of them to read-only staging
  files, and only after every copy succeeds renames them over the installed files. A failed copy
  deletes all staging files and leaves the previous install's code files untouched.
- **The APK chmod to `755` is gone.** Only the package directory is set to `755`; cloned base and
  split APKs are never made writable after being secured. `package.ini` (the package cache) keeps
  its existing mode handling because it is not loaded as dex code.
- **Cleanup.** Stale `.apk-stage-*.tmp` files from interrupted installs are removed at install
  time, and old split APKs that are not part of the new install are deleted after a successful
  update. Uninstalling still removes the whole package directory; read-only files can be deleted
  because their parent directory is writable.

### Existing clones are healed automatically
- **Healing when packages load.** `VAppManagerService.loadPackageInnerLocked` now makes the
  private base APK and split APKs read-only when packages are loaded at startup. Only files whose
  canonical parent is the package's own `virtual/data/app/<package>/` directory are touched;
  `dependSystem` clones that reference real phone APKs are skipped.
- **Final guard before binding.** `VClientImpl.bindApplicationNoCheck` checks the guest
  `ApplicationInfo`'s `sourceDir` and `splitSourceDirs` and makes writable files read-only before
  creating the guest context/class loader, logging a warning if any path is missing or still
  writable. The v1.1.2 launch diagnostics remain in place, so a failure (if any) still names the
  exact step and exception.

### Tests
- **New `ClonedApkFilesTest`** (8 JVM tests): enforcing read-only and idempotency, rejecting
  missing files/directories, staging a copy as a read-only temp file with exact bytes, replacing
  an existing read-only APK while keeping the new content read-only and leaving no staging files,
  hardening base + split paths, reporting missing paths, and leaving no partial staging files when
  the source is missing or the staged file is absent.
- **Full suite: 49/49 JVM unit tests pass** (41 previous + 8 new).

## Permissions and manifest changes

- **No new Android permissions.** The permission set is unchanged: `INTERNET`,
  `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_DATA_SYNC` (plus AndroidX's signature-level
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`).
- `<queries>` is unchanged (`MAIN`/`LAUNCHER` and `MAIN`/`HOME`); `QUERY_ALL_PACKAGES` is still not
  requested.
- No changes to the calculator, vault encryption, PIN/lockout, `FLAG_SECURE`, auto-lock, Home page
  or Launcher picker behavior. Cleartext HTTP remains allowed only so cloned apps can use plain
  HTTP; CalcVault's calculator/vault code still performs no network I/O.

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
| Version | `1.1.3` (versionCode 6) |
| Min / target SDK | 26 / 35 |
| Label | `Calculator` |
| APK size | 13,976,110 bytes (~13.33 MiB; minification/resource shrinking still disabled for VirtualApp reflection) |
| APK SHA-256 | `cd05470a784e476ded49f31dd2278af666ac71bc665858ef8b711d45b1b850f2` |
| Signer certificate SHA-256 | `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427` (same as v1.0.0–v1.1.2) |
| Signer | `CN=CalcVault, OU=Open Source, O=CalcVault, L=Internet, ST=Internet, C=US` (RSA 4096; APK Signature Scheme v2) |
| Native libraries | unchanged from v1.1.2 (no JNI changes): `libva++.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64`, NDK r27d, stripped, 16 KB page aligned |
| Checks | 49/49 JVM unit tests pass (8 new `ClonedApkFilesTest` tests); `testDebugUnitTest assembleRelease` succeeds; `apksigner verify` passes (v2, 1 signer, expected certificate); `zipalign -c -P 16 4` passes; manifest inspected (`versionCode=6`, `versionName=1.1.3`, same permissions/version queries) |
| Not verified | **No on-device or emulator runtime test was performed by the maintainer for v1.1.3**: cloned-app launch success for Clock and other apps, startup healing of existing v1.1.1/v1.1.2 clones, split-APK install/replace on device, and Android 13–16 behavior remain to be confirmed at runtime. Real-device tests by the user confirmed the Home/Launcher/clone-list UI (v1.1.1) and the step-level `SecurityException: Writable dex file ...` snackbar at step `bind guest application` (v1.1.2) that this release fixes |

- **Build environment:** compilation, JVM tests, APK/manifest/signature inspection only. Please
  report device results and crashes via GitHub Issues.

## Upgrading

- Install directly over v1.1.0–v1.1.2 (same signing key); existing vault data, cloned apps and PIN
  remain valid.
- Existing clones (including Clock) are healed on startup: their private `base.apk` and split
  APKs are made read-only when packages load, so **re-cloning is normally not required**. If Clock
  still fails after installing v1.1.3, remove the Clock clone and clone it again from the phone so
  its files are written fresh by v1.1.3.
- The preferred launcher remains in app-private SharedPreferences (`calcvault_prefs`); nothing new
  is stored outside the encrypted vault.

## Known limitations

- The v1.1.3 read-only APK fix is not device-verified yet; see the reality check above.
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

## If a cloned app still fails after v1.1.3

Please open a GitHub issue with:
- phone model, Android version and OEM/ROM build (for example from **Settings → About phone**);
- whether Clock is the built-in system Clock or an installed app, and its package name/version if
  known (built-in clocks are often split/isolated-split APKs);
- the exact snackbar text (it names the failing step and exception detail);
- whether removing and re-cloning Clock changes the result;
- whether a simple non-system app also fails when cloned from the phone, and the install result;
- `adb logcat` lines captured while launching, filtered for `CalcVault`,
  `TransactionHandlerProxy`, `TransactionHandlerStub`, `VClientImpl`, `VirtualActivityStack`,
  `VActivityManager`, `VirtualCore`, `PackageParserCompat`, `VAppManagerService`,
  `ClonedApkFiles`, `HiddenApiBypass`, `ActivityTaskManager`, `AndroidRuntime`,
  `TransactionExecutor` and `TrustManagerFactory`.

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
