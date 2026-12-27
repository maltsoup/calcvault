# CalcVault v1.1.1 — home page, launcher picker, cloned-app launch fixes

Adds a launcher-style **Home** page as the default screen after unlock, lets you choose and open a
home launcher already installed on your phone (such as Lawnchair), and fixes several known causes
of cloned apps opening to a black screen. The calculator, encrypted vault and key wrapping are
unchanged from v1.1.0.

> **Reality check before installing.** The virtual space, the new Home page and the launcher picker
> were **not run on a physical device or emulator** while building this release (emulators were
> skipped due to low RAM and no device was attached). The cloned-app launch fixes are based on AOSP
> Android 9–16 signatures and logs from similar VirtualApp forks, and are covered by new JVM
> signature tests, but runtime behaviour on your Android version and ROM is still unverified. If a
> cloned app still opens to a black screen, please report your device/Android version with logcat
> lines (see the end of these notes).

## What's new

### Home page (default after unlock)
- Unlocking the vault now lands on an original Compose **Home** page instead of the Photos tab:
  greeting and live clock, a summary card with your encrypted vault counts (Photos / Videos /
  Files — tap a count to open that tab), a grid of cloned apps, and a launcher card.
- The bottom navigation still has the five vault tabs (`Photos`, `Videos`, `Files`, `Apps`,
  `Settings`). A **Home** button in the top bar returns to Home from any tab.
- **Back** from a tab now returns to Home; **Back** on Home locks the vault. The lock icon still
  locks immediately, and leaving the app (including opening a cloned app or another launcher)
  locks the vault automatically.
- Cloned apps shown in the Home grid are the same virtual-space apps managed in the Apps tab; tap
  one to launch it (with a spinner while it starts and an error snackbar if it fails).

### Launcher picker (Lawnchair support)
- New **Launcher** card on Home and in **Settings → Home launcher** lists home launchers already
  installed on the phone (detected through Android's `HOME` intent; for example Lawnchair if you
  have installed it separately).
- Select a preferred launcher (stored in app-private preferences), tap **Open** to launch it, or
  tap **Default home settings** to open Android's own screen for choosing the default home app.
  CalcVault does not bundle Lawnchair or any other launcher; it only lists and starts launchers you
  installed yourself.
- If Lawnchair is not installed, an optional **Get Lawnchair** button opens
  `https://github.com/LawnchairLauncher/lawnchair/releases/latest` in your browser. This is the
  only external link and only opens when you tap it; CalcVault still makes no network calls of its
  own.
- Opening another launcher sends Calculator to the background, so the vault locks; returning to
  Calculator requires your PIN.

### Cloned-app black-screen fixes (virtual space)
- **Exact API 28–36 transaction handler overrides.** The hidden
  `android.app.ClientTransactionHandler` stub and `TransactionHandlerProxy` now carry the complete
  union of Android 9 through Android 16 overloads with exact binary parameter types — including
  `handleAttachSplashScreenView` (2- and 3-arg), `handlePictureInPictureStateChanged` with the
  exact `PictureInPictureUiState` type, window-context callbacks, the 4-arg
  `handleActivityConfigurationChanged`, `reportRelaunch` overloads, and the 4-arg
  `handleLaunchActivity` — plus concrete delegation for `scheduleTransaction`,
  `executeTransaction` and `isExecutingLocalTransaction`. Previously the proxy was missing
  newer framework overloads, which can throw `AbstractMethodError` when a guest activity launches
  (notably splash-screen and picture-in-picture callbacks on Android 12+).
- **New hidden-class stubs** for `android.window.ActivityWindowInfo`,
  `android.window.WindowContextInfo` and
  `android.window.SplashScreenView$SplashScreenViewParcelable` (binary name preserved).
- **Network security configuration refresh.** In the guest process,
  `VClientImpl.bindApplicationNoCheck` now also calls the hidden
  `NetworkSecurityConfigProvider.handleNewApplication(mInitialApplication)` on API 30+ (wrapped
  defensively). VirtualApp binds guest apps without going through
  `ActivityThread.handleBindApplication`; refreshing the provider avoids
  `TrustManagerFactory not initialized` failures in network-using cloned apps.
- **Launch failure feedback.** `VirtualSpace.launchApp` registers an `IUiCallback` on the launch
  intent before starting the guest (`IUiCallback.aidl` gains `onOpenFailedWithReason`). The guest
  reports preparation failures, missing launch data, registration/binding failures, activity
  crashes and launch exceptions with a short reason through `VClientImpl.notifyLaunchFailed(...)`
  and `AppInstrumentation`. The host waits up to 12 seconds for the first resume or failure
  callback, shows the reason in a snackbar, and still reports late failures if they arrive after
  the timeout — instead of silently leaving a blank/black task.
- **New JVM signature test** (`ClientTransactionHandlerSignaturesTest`) locks down the exact
  API 28–36 descriptor union, asserts the stub declares exactly those methods, and asserts the
  proxy concretely overrides every one of them. The test suite is now **28 tests** (24 previous +
  4 new).

## Permissions and manifest changes

- **No new Android permissions.** The permission set is unchanged from v1.1.0: `INTERNET`,
  `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_DATA_SYNC` (plus AndroidX's signature-level
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`).
- **Package visibility:** `<queries>` now includes a second `MAIN`/`HOME` intent block (in addition
  to `MAIN`/`LAUNCHER`) so the Launcher card can see installed home launchers on Android 11+.
  `QUERY_ALL_PACKAGES` is still **not** requested.
- No dangerous runtime permissions, no new exported components, no changes to the vault crypto,
  lockout, `FLAG_SECURE` or auto-lock design.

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
| Version | `1.1.1` (versionCode 4) |
| Min / target SDK | 26 / 35 |
| Label | `Calculator` |
| APK size | 13,959,726 bytes (~13.31 MiB; minification/resource shrinking still disabled for VirtualApp reflection) |
| APK SHA-256 | `745074aeeef1a2621879ae80635f2403e15c17524d14623b0522ad9b446253cf` |
| Signer certificate SHA-256 | `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427` (same as v1.0.0/v1.0.1/v1.1.0) |
| Signer | `CN=CalcVault, OU=Open Source, O=CalcVault, L=Internet, ST=Internet, C=US` (RSA 4096; APK Signature Scheme v2) |
| Native libraries | unchanged from v1.1.0: `libva++.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64`, NDK r27d, stripped, 16 KB page aligned; dependency shims for `armeabi`, `x86` |
| Checks | 28/28 JVM unit tests pass (including 4 new `ClientTransactionHandler` signature tests); `testDebugUnitTest assembleRelease` succeeds; `apksigner verify` passes (v2, 1 signer); `zipalign -c -P 16 4` passes; merged manifest inspected (`versionCode=4`, `versionName=1.1.1`, `MAIN`/`HOME` query present) |
| Not verified | **No on-device or emulator runtime test** was performed: Home page layout/behavior, launcher detection/launch/default-home settings, cloned-app launch after the black-screen fixes (including ChatGPT/Discord), split installs, guest icons/labels, `FLAG_SECURE` handoff, and Android 13–16 compatibility remain untested at runtime in this build |

- **Build environment:** compilation, JVM tests, APK/manifest/signature inspection only. Please
  report device results and crashes via GitHub Issues.

## Upgrading

- Install directly over v1.1.0/v1.0.1 (same signing key); existing vault data, cloned apps and PIN
  remain valid. Previously selected tab state is not persisted across unlocks, so after upgrading
  the vault opens on the new Home page.
- The preferred launcher is stored in app-private SharedPreferences (`calcvault_prefs`); it is not
  part of the encrypted vault and is cleared with app data.

## Known limitations

- The virtual space, Home page and launcher picker are untested on real hardware in this build.
- **No Google Play Store / GMS / Google account sign-in / purchases.** Apps needing Play services,
  Play Integrity or device attestation may crash, show errors or open to a black screen for reasons
  outside CalcVault's control (the cloned app itself may not support running without GMS).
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

## If a cloned app still opens to a black screen

Please open a GitHub issue with:
- phone model, Android version and OEM/ROM build;
- the app name/package and whether it was cloned from the phone or installed from an APK;
- `adb logcat` lines captured while launching, filtered for `CalcVault`,
  `TransactionHandlerProxy`, `TransactionHandlerStub`, `HCallbackStub`, `ActivityTaskManager`,
  `AndroidRuntime`, `VirtualCore`, `TransactionExecutor`, `TrustManagerFactory` and
  `Background activity launch`.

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
