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
   should be able to start them).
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

   Modified Java/AIDL files beyond `DaemonService.java`: `ClientTransactionHandler.java`,
   `TransactionHandlerProxy.java`, `VClientImpl.java`, `AppInstrumentation.java`,
   `TransactionHandlerStub.java`, `IUiCallback.aidl`, plus the new mirror/stub files listed above.

## Thread-safety / behaviour notes

- The app calls `VirtualCore.get().startup()` in `attachBaseContext` before any activity or service
  starts. The `:x` engine process is started on demand when the main process first talks to the
  `BinderProvider` content provider.
- `VActivityManager.get().startActivity(intent, 0)` is used directly (the fork sample's
  `LoadingActivity` wrapper is not needed).
- The library and native sources are kept in sync with `libva++.so`; if you patch files under
  `src/main/jni`, rerun `scripts/build-virtualapp-native.sh`.
