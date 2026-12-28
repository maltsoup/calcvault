# VirtualApp module (`:virtualapp`)

This directory contains the Android library module that powers CalcVault's **experimental virtual
space** (the “Apps” tab). It is a modified copy of the `lib` module from the open-source
[ISEKHON/VirtualApp](https://github.com/ISEKHON/VirtualApp) fork (branch `main`, snapshot at commit
`b3c634ad7941765df3da84a207aca94b7861afae`, 2026-03-05), which in turn is based on
[asLody/VirtualApp](https://github.com/asLody/VirtualApp) and carries Android compatibility work from
VirtualXposed / weishu's libraries.

## License and attribution

- The upstream fork distributes this code under the **Apache License 2.0**; a verbatim copy of the
  fork's license text is in [`LICENSE-APACHE-2.0`](LICENSE-APACHE-2.0).
- The original `asLody/VirtualApp` repository does not contain a `LICENSE` file, and its upstream
  licensing is historically ambiguous. CalcVault relies on the fork's Apache-2.0 grant and provides
  attribution to asLody/VirtualApp in the repository-root `NOTICE` file.
- The bundled engine also contains components under other licenses, documented in `NOTICE`:
  - Cydia Substrate native hook components (Jay Freeman / saurik) under **LGPL-3.0-or-later**
    (`licenses/LGPL-3.0.txt`); their source is in `src/main/jni/Substrate` and is compiled into
    `libva++.so`.
  - And64InlineHook (Rprop) and fake_dlfcn (avs333) under the **MIT License** (notices in source).
  - fbjni (Facebook, Inc.), whose bundled source headers declare a **BSD-style license** (current
    upstream is Apache-2.0; the fork snapshot has no upstream LICENSE file).
  - Hacker Disassembler Engine 64 (Vyacheslav Patkov) with its copyright notice in source.
- The `:virtualapp` Gradle module links Maven artifacts: `me.weishu:epic` (Apache-2.0),
  `me.weishu:free_reflection` (MIT), `org.lsposed.hiddenapibypass` (Apache-2.0), and
  `me.weishu.exposed:exposed-core` / `exposed-xposedapi` from `android-hacker/exposed` (no LICENSE
  file in that repository; the related VirtualXposed project is GPL-3.0). Xposed module loading is
  disabled in CalcVault, but those artifacts remain linked as engine dependencies; their
  provenance is flagged as ambiguous in `NOTICE`.
- CalcVault is not affiliated with or endorsed by any of these projects.

## Local changes relative to the fork

Only the fork's `lib` module is vendored here; the sample `app`, `app-plugin` and Xposed UI code are
not included. Changes made for CalcVault:

1. **Modern Gradle/AGP build** — `build.gradle.kts` rewritten for AGP 8.7.3 / compileSdk 35 /
   minSdk 26 / Java 17, with AIDL and BuildConfig enabled. The fork's bundled
   `libs/hiddenapibypass-6.2.jar` is replaced by the Maven artifact
   `org.lsposed.hiddenapibypass:hiddenapibypass:6.1` (same dependency the fork declares).
2. **Manifest stripped of permissions/features** — `src/main/AndroidManifest.xml` is the fork's
   library manifest with all 187 `<uses-permission>` / `<uses-feature>` entries removed. The host
   app manifest declares the small permission set it actually wants instead. Stub activities,
   services, providers and the chooser/resolver stubs are kept unchanged.
3. **`DaemonService.java`** —
   - foreground notification channel name changed to “Calculator background service” (disguise);
   - `onTimeout(int)` / `onTimeout(int, int)` overrides stop the service cleanly when Android 14/15
     foreground-service limits expire, instead of risking an ANR;
   - `showNotification` is left enabled (the engine's `.no_notification` flag would skip
     `startForeground` and break its foreground service on Android 8+).
4. **Native build (`src/main/jni/Application.mk`)** — `APP_PLATFORM` raised to `android-26`
   (CalcVault's minSdk), added `-Wno-error=vla-cxx-extension -Wno-vla-cxx-extension
   -Wno-error=format-security` for Clang 18 (NDK r27), and `-Wl,-z,max-page-size=16384` so the
   libraries are compatible with 16 KB memory-page devices.
5. **Prebuilt native libraries** — `src/main/jniLibs/{arm64-v8a,armeabi-v7a,x86_64}/libva++.so`
   are compiled from `src/main/jni/` with NDK r27d (`27.3.13750724`) and checked in so Gradle builds
   do not need the NDK. Rebuild with `../scripts/build-virtualapp-native.sh`. The prebuilt outputs
   are stripped (`ndk-build`'s `libs/<abi>` output).
6. **Host integration** — CalcVault's `CalcVaultApplication` calls `VirtualCore.get().startup()` in
   `attachBaseContext` and `VirtualCore.get().initialize()` in `onCreate` for every process, writes
   `.disable_xposed` so Xposed module loading stays off, excludes `me.weishu.exposed.LogcatService`
   (an exported service declared by `exposed-core`) in the app manifest, and forces the engine stub
   activities `ShortcutHandleActivity`, `ChooserActivity` and `ResolverActivity` to
   `android:exported="false"` (they are launched with explicit in-app intents, so only CalcVault
   should be able to start them). Since v1.1.4 the host `<application>` also sets
   `android:largeHeap="true"` so cloned apps that request a large heap (they run in CalcVault's
   stub processes) get the larger heap ceiling; this is a manifest flag, not a permission.
7. **Activity-launch compatibility (black-screen fixes)** —
   - `src/main/java/android/app/ClientTransactionHandler.java` is a compile-time AOSP-derived stub
     expanded to the union of every abstract/concrete method declared by Android 9 through Android
     16 (API 28–36), with exact binary parameter types.
   - `src/main/java/android/app/TransactionHandlerProxy.java` overrides every overload with exact
     descriptors and delegates to the original `ActivityThread` handler (including concrete
     `scheduleTransaction`, `executeTransaction` and `isExecutingLocalTransaction`, splash-screen
     and `PictureInPictureUiState` callbacks, window-context callbacks, relaunch/`reportRelaunch`
     overloads). `launchActivity` reports preparation/launch failures to the host callback via
     `VClientImpl.notifyLaunchFailed(...)`.
   - New hidden-class stubs: `android/window/ActivityWindowInfo.java`,
     `android/window/WindowContextInfo.java`, and
     `android/window/SplashScreenView$SplashScreenViewParcelable.java`.
   - `mirror/mirror/android/security/net/config/NetworkSecurityConfigProvider.java` plus an explicit
     `handleNewApplication(mInitialApplication)` call in `VClientImpl.bindApplicationNoCheck` on
     API 30+ (wrapped defensively) refresh Android's hidden network-security configuration for each
     bound guest app so `TrustManagerFactory` can initialise in network-using clones.
   - `VClientImpl` stores the launch callback from the intent (`setUiCallbackFromIntent`),
     `AppInstrumentation` reports activity-creation crashes with a reason, and
     `IUiCallback.aidl` gains `onOpenFailedWithReason(packageName, userId, reason)`.
   - `TransactionHandlerStub` still swaps `TransactionExecutor.mTransactionHandler` for the proxy;
     API 26/27 continue to use `HCallbackStub`.
   - The JVM test `ClientTransactionHandlerSignaturesTest` in the app module asserts the exact
     API 28–36 descriptor union, that the stub declares exactly those methods, and that the proxy
     concretely overrides all of them.

8. **Launch diagnostics and NPE/split-metadata hardening (v1.1.2)** —
   - `helper/utils/LaunchDiagnostics.java` (pure Java) formats prepare failures as
     `The cloned app could not be prepared at step '<step>': <Exception>: <detail>` (single line,
     bounded), formats open crashes, converts nullable reflection task ids to `-1`, and resolves
     task affinity without dereferencing a possibly-null `ActivityInfo.applicationInfo`.
   - `TransactionHandlerProxy.prepareLaunchActivity` labels each phase (`read launch record`,
     `parse launch intent`, `resolve activity application info`, `attach launch callback`,
     `register process`, `bind guest application`, `resolve task id`, `apply launch record`,
     `register activity`), resolves a missing guest `ActivityInfo.applicationInfo` from
     `VPackageManager`, and guards failure delivery. `VActivityManagerService.onActivityCreated`
     wraps runtime errors with the component name.
   - `VClientImpl` adds `resolveCurrentTaskId(token)` (no null unboxing from
     `IActivityManager.getTaskForActivity`), removes the one-element `new String[1]` `splitNames`
     hack, and checks/handles null package name, device info, main thread, installed app info,
     `ApplicationInfo`, package context, cache dir, `LoadedApk`, class loader and `Application`;
     the bind lock is released in `finally` and before `Application.onCreate()`. Provider,
     receiver, I/O redirector, class-loader and context helpers are null-guarded.
   - `server/pm/parser/SplitApkMetadata.java` validates split install metadata and normalizes
     `ApplicationInfo` split names/source dirs/class-loader names/dependencies/isolated flag
     (degrading to base-only when incomplete). `PackageParserEx.initApplicationInfoBase` applies it,
     `mirror/android/content/pm/ApplicationInfoHidden.java` exposes the hidden fields,
     `VAppManagerService.installPackage` validates splits, checks source split files and keeps
     private and cached `splitCodePaths` aligned.
   - `helper/utils/SharedLibraries.java` deduplicates appended shared-library entries in
     `VPackageManager`; `ActivityStack`, `TaskRecord`, `VActivityManagerService`,
     `ActivityManagerStub`, `ComponentUtils`, `StubActivity`, `StubActivityRecord`,
     `HCallbackStub` (legacy launch path), `VirtualRuntime` and `VClientImpl` receive null guards.
   - `app/.../virtual/VirtualSpace.kt` maps phone split APKs to safe deduplicated `.apk` names
     derived from manifest split names, verifies split files are readable, and keeps APK-picker
     installs base-only. Tests: `LaunchDiagnosticsTest` (13 JVM tests) covers formatting, task-id
     and affinity fallbacks, shared libraries and split validation/normalization.

   Modified Java/AIDL files beyond `DaemonService.java`: `ClientTransactionHandler.java`,
   `TransactionHandlerProxy.java`, `VClientImpl.java`, `AppInstrumentation.java`,
   `TransactionHandlerStub.java`, `IUiCallback.aidl`, `VirtualRuntime.java`,
   `ActivityManagerStub.java`, `HCallbackStub.java`, `VPackageManager.java`, `StubActivity.java`,
   `ComponentUtils.java`, `StubActivityRecord.java`, `ActivityStack.java`, `TaskRecord.java`,
   `VActivityManagerService.java`, `VAppManagerService.java`, `PackageParserEx.java`, plus the new
   mirror/stub/helper files listed above and `SplitApkMetadata.java`, `LaunchDiagnostics.java`,
   `SharedLibraries.java`, `ApplicationInfoHidden.java`, `ClonedApkFiles.java`.

9. **Read-only cloned APK storage (v1.1.3)** — Android 14+ (API 34+) throws
   `SecurityException: Writable dex file '...' is not allowed.` when a class loader tries to load
   dex from an APK the app can write to. The engine previously chmod-ed the private
   `data/app/<pkg>/base.apk` copy to `755`, which hit this on device at step
   `bind guest application`.
   - `helper/utils/ClonedApkFiles.java` (pure Java, JVM-tested) verifies read-only state, copies
     APKs to read-only staging files (`.apk-stage-*.tmp`) in the destination directory, and moves
     them into place with rename(2) so an existing read-only APK can be replaced during updates.
     It also hardens a base path plus split paths in place.
   - `VAppManagerService.installPackage` validates all base/split sources, stages every copy as
     read-only, commits all renames only after every copy succeeds, removes orphaned split APKs
     and stale staging files, and chmods only the package directory (`755`) — never the APK
     itself. `loadPackageInnerLocked` heals existing private clones (base + splits inside the
     package directory only; `dependSystem` clones and external APKs are never touched), and
     `VClientImpl.bindApplicationNoCheck` re-checks the guest `ApplicationInfo` code paths before
     binding as a final guard.
   - `VAppManagerService.chmodPackageDictionary` (package cache `package.ini`) is unchanged; the
     APK chmod to `755` was removed. Tests: `ClonedApkFilesTest` (8 JVM tests) covers read-only
     enforcement, staging, replacing read-only files, split hardening and cleanup on failure.

10. **Local cloned-app crash capture (v1.1.4)** —
    - New `helper/crash/GuestCrashStore.java` (pure Java, no Android framework imports) writes
      bounded uncaught-exception reports (max 48K chars, newest 8 kept) to the host app's private
      `filesDir/guest-crashes/` using `crash-<timeMs>-<random>.txt` files. Reports contain time
      (epoch + UTC), guest package, process, thread, extra context lines, a `---` separator and
      the Java stack trace; header values are single-line sanitized/bounded, reads are bounded,
      and all errors are swallowed so diagnostics never throw. `write`, `writeAt` (test seam),
      `format`, `list`, `latest`, `clear` and `directory` are public/static.
    - `VClientImpl.setupUncaughtHandler` (default handler) and `RootThreadGroup.uncaughtException`
      call the new `recordGuestCrash(t, e)` before the engine's existing `CrashHandler`/previous
      handler runs. `recordGuestCrash` collects device manufacturer/model, Android API/release,
      ABIs, host version, guest target SDK, guest source dir, split dirs and native library dir
      (all best-effort) and writes the report via `GuestCrashStore.write`; the engine's existing
      crash handling is unchanged. The host app's `ClonedAppDiagnostics` combines these reports
      with Android's `getHistoricalProcessExitReasons` (API 30+, own stub processes only) and
      shows them in the unlock dialog and Settings; nothing is uploaded.
    - No new permissions and no JNI changes. Tests: `GuestCrashStoreTest` (7 JVM tests) covers
      formatting, truncation, header sanitization/context, write/list ordering, retention pruning,
      package filtering/latest lookup and clear; `ClonedAppFailuresTest` (9 JVM tests) covers exit
      classification/descriptions, Java-vs-exit dedupe, launch-window matching, report formatting
      and launch-record encoding/decoding. Full app suite at v1.1.4: 65 JVM tests.

11. **Clock task-reorder fix and launch-failure capture (v1.1.5)** —
    - `server/am/ActivityStack.java`: when reusing an existing task, `moveTaskToFront` is skipped if
      the reuse task is the source/front task, and any remaining call is wrapped in try/catch
      (`SecurityException`/`Throwable`, logged via `VLog.w`) so Android 16's
      `Permission Denial: moveTaskToFront() ... requires android.permission.REORDER_TASKS` no
      longer crashes a guest app (reported from Clock's options menu). The host manifest adds the
      normal install-time `android.permission.REORDER_TASKS`.
    - `GuestCrashStore` gains `writeLaunchFailure` / `writeLaunchFailureAt` /
      `formatLaunchFailure` and a `Kind:` header (`crash` or `launch`); `Entry.kind` /
      `Entry.isLaunchFailure()` let the host store engine-side launch errors alongside Java crash
      reports in the same bounded `guest-crashes` store. Misspelled/missing `Kind:` headers default
      to `crash`. Existing 48K/8-file bounds and 48K report cap still apply.
    - `ClonedAppDiagnostics.recordLaunchFailure` writes a `Kind: launch` report with host process,
      host version, Android API/release, device, guest label, recorded launch time and the
      engine error message (called from `VirtualSpaceController.launch` for immediate and late
      launch errors). Exit-reason collection now includes the `:x` engine process (labelled
      “engine process”), uses 32 history entries and a shared `isFailureExitReason(reason, status)`
      classifier covering fatal signals (except SIGKILL 9 / SIGTERM 15), `EXCESSIVE_RESOURCE_USAGE`,
      `DEPENDENCY_DIED`, `UNKNOWN`, `OTHER` and non-zero `EXIT_SELF`; normal user/package/freezer
      stops and low-memory kills remain excluded. The host UI polls `latestUnseen` every 2s while
      unlocked and on resume instead of once per unlock.
    - No JNI changes. Tests: `GuestCrashStoreTest` (9 JVM tests, +2 launch-failure round-trip and
      formatting/bounds), `ClonedAppFailuresTest` (9 JVM tests, updated exit classification),
      new `LauncherModelTest` (8 JVM tests) for launcher pages/rows/filter/prefs. Full app suite:
      75 JVM tests.

12. **Connectivity UID rewrite for Android 16 (v1.1.6)** —
    - `client/hook/proxies/connectivity/ConnectivityStub.java` now registers
      `ReplaceUidMethodProxy` for `getNetworkInfoForUid` (UID argument index 1),
      `getActiveNetworkForUid` (index 0) and `getActiveNetworkInfoForUid` (index 0). The guest
      app process sees its virtual UID from hooked `Process.myUid()` (libcore `Os` hooks), but
      binder calls reach `system_server` under the real host UID; Android 16's
      `ConnectivityService` rejects a mismatched UID with
      `SecurityException: Requires one of the following permissions: ACCESS_DOWNLOAD_MANAGER,
      NETWORK_STACK, MAINLINE_NETWORK_STACK` (reported from Discord/Cronet's
      `getNetworkInfoForUid`). The hook replaces `getVUid()`/`getBaseVUid()` with
      `getRealUid()` (real host UID) and leaves all other arguments/UIDs untouched.
    - `client/hook/base/ReplaceUidMethodProxy.java` now guards `args == null`, out-of-range index
      and non-`Integer` arguments before reading/assigning the argument, because method proxies
      are keyed by method name and can match overloads with different signatures (also protects
      the existing libcore/network-management usages).
    - No new permission, AIDL, API-level fork, JNI/native change or app-side change beyond the
      launcher alignment and version bump. App tests for v1.1.6: 78 JVM tests across 10 classes
      (11 `LauncherModelTest` tests, +3 launcher cases). The connectivity fix has not yet been
      verified on a device by the maintainer.

13. **Dynamic broadcast receiver flag fix for Android 14–16 (v1.1.7)** —
    - `client/env/SpecialComponentList.java`: added `android.intent.action.PROXY_CHANGE` to
      `SYSTEM_BROADCAST_ACTION` so Cronet's `ProxyChangeListener` protected-broadcast registration
      is not rewritten to `_VA_protected_*`; added `isSystemBroadcastAction(action)`.
    - `client/hook/proxies/am/MethodProxies.java` (`RegisterReceiver`, inherited by
      `RegisterReceiverWithFeature`): detects when every action in the filter is a passthrough
      system broadcast; otherwise, on API 33+, if the guest supplied neither `RECEIVER_EXPORTED`
      nor `RECEIVER_NOT_EXPORTED`, adds `RECEIVER_NOT_EXPORTED` (or `RECEIVER_EXPORTED` when
      `RECEIVER_VISIBLE_TO_INSTANT_APPS` is set). Argument indices derive from the existing
      per-API receiver/filter/permission indices (flags are `mRequiredPermissionIndex + 2`: index 6
      for `registerReceiver`, index 8 for `registerReceiverWithFeature` on Android 12+). Fixes the
      Android 16 `SecurityException: One of RECEIVER_EXPORTED or RECEIVER_NOT_EXPORTED should be
      specified…` reported from Discord/Cronet in v1.1.6, and the same crash class for any guest
      registering custom-action dynamic receivers.
    - No new permission, manifest or JNI change. App tests remain 78 JVM tests across 10 classes.
      Not yet verified on a device by the maintainer.

14. **Bundled Lawnchair guest support (v1.1.9)** —
    - `client/hook/base/DefaultMethodProxy.java` (new): type-aware fallback `MethodProxy` (void →
      null, primitive zeros, arrays, `ParceledListSlice`, mutable `List`/`Map`/`Set`, `Object`
      identity methods) used only when no explicit method-name proxy exists.
    - `client/hook/base/MethodInvocationStub.java`: optional fallback proxy consulted on
      `mInternalMethodProxies` misses, plus null/empty-safe argument logging.
    - `mirror/android/content/pm/ILauncherApps.java`: `Stub.asInterface` marked
      `@MethodParams({IBinder.class})` so `BinderInvocationProxy` can replace the service.
    - `client/hook/proxies/pm/LauncherAppsStub.java`: rewritten. Exposes cloned guest apps
      (excluding `app.lawnchair` and the host package) plus host synthetic vault shortcuts
      discovered from the host manifest's `VAULT_TARGET` meta-data; never exposes normal phone
      apps. Returns the AOSP version-specific client types (`ParceledListSlice<ResolveInfo>` on
      API 26–30, `ParceledListSlice<LauncherActivityInfoInternal>` / `LauncherActivityInfoInternal`
      on API 31+, reflective constructors for `LauncherActivityInfoInternal`,
      `IncrementalStatesInfo` and `LauncherUserInfo`), and launches host shortcut components
      through the host context while guest components go through `VActivityManager`.
      A `DefaultMethodProxy` fallback prevents unknown AIDL methods from reaching the host.
    - `client/hook/proxies/user/UserManagerStub.java`: rewritten to virtualize a single primary
      system user (id 0) and its profiles/serials/restrictions/properties/listener no-ops with a
      reflective 5-arg `UserInfo` constructor and `DefaultMethodProxy` fallback.
    - `client/hook/proxies/appwidget/AppWidgetManagerStub.java`: rewritten to return empty
      `ParceledListSlice`/Bundle/id arrays and false/void defaults for widgets with a
      `DefaultMethodProxy` fallback.
    - No JNI change. App-side: bundled asset verified by SHA-256, installed and launched as guest
      Home; six non-exported vault shortcut trampolines added; manifest gains normal install-time
      permissions only. App tests for v1.1.9 include `ManifestPermissionsTest` and
      `BundledLauncherTest` (details in the release notes). Runtime behavior of these hidden-API
      stubs and of the bundled Lawnchair guest has not been verified on a device.

## Thread-safety / behaviour notes

- The app calls `VirtualCore.get().startup()` in `attachBaseContext` before any activity or service
  starts. The `:x` engine process is started on demand when the main process first talks to the
  `BinderProvider` content provider.
- `VActivityManager.get().startActivity(intent, 0)` is used directly (the fork sample's
  `LoadingActivity` wrapper is not needed).
- The library and native sources are kept in sync with `libva++.so`; if you patch files under
  `src/main/jni`, rerun `scripts/build-virtualapp-native.sh`.
