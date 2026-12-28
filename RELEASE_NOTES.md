# CalcVault v1.1.7 — Android 14–16 dynamic broadcast receiver fix

This release fixes the **Android 16 Dynamic Receiver `SecurityException`** captured in the
user-supplied **v1.1.6 Discord diagnostic report**, and addresses the same crash class for every
cloned app that registers a broadcast receiver dynamically. It is a small engine-only follow-up
to v1.1.6 (the launcher Home is unchanged in this release).

> **Reality check before installing.** v1.1.7 was built and checked locally with compilation,
> **78 passing JVM unit tests**, and APK/manifest/signature inspection only — **no device or
> emulator run was performed by the maintainer**. The fix is based directly on the copied v1.1.6
> diagnostics report, the VirtualApp source, and Android 14–16 AOSP framework sources, but has
> **not yet been re-tested on the user's device**. If an app still crashes, copy the diagnostic
> report — see [“If a cloned app still fails”](#if-a-cloned-app-still-fails).

## What the v1.1.6 report showed

After v1.1.6 fixed the ConnectivityService UID rejection, Discord progressed further and crashed
again while initialising Cronet:

```
android.net.http.internal.org.chromium.base.JniAndroid$UncaughtExceptionException
  at ... CronetUrlRequestContextJni.initRequestContextOnInitThread
  at ... ProxyChangeListener.start → registerBroadcastReceiver
Caused by: java.lang.SecurityException: io.github.maltsoup.calcvault:
  One of RECEIVER_EXPORTED or RECEIVER_NOT_EXPORTED should be specified when a
  receiver isn't being registered exclusively for system broadcasts
  at IActivityManager$Stub$Proxy.registerReceiverWithFeature
  at com.lody.virtual.client.hook.proxies.am.MethodProxies$RegisterReceiver.call
```

**Root cause.** Cronet's `ProxyChangeListener` registers for the protected system broadcast
`android.intent.action.PROXY_CHANGE` using the legacy two-argument
`registerReceiver(receiver, filter)` overload, which supplies flags `0`. On Android 14+ (for apps
targeting API 33+), `ActivityManagerService` requires dynamic receivers to pass
`RECEIVER_EXPORTED` or `RECEIVER_NOT_EXPORTED` unless **every** action in the filter is a protected
system broadcast. VirtualApp's `SpecialComponentList.protectIntentFilter` did not recognise
`PROXY_CHANGE`, so it rewrote the action to `_VA_protected_android.intent.action.PROXY_CHANGE`.
The system then saw a non-protected action with no export flag and rejected the registration.

The same problem affected **any cloned app** calling the legacy `registerReceiver` overload with a
custom action (a very common pattern in Android apps — analytics, WorkManager, Firebase/Play
services, React Native modules, etc.), which is consistent with many apps failing on v1.1.6.

## What changed

- **Protected broadcast passthrough** — `android.intent.action.PROXY_CHANGE` was added to
  `SpecialComponentList.SYSTEM_BROADCAST_ACTION`, so it is no longer rewritten to a virtual
  `_VA_protected_*` action. The system recognises it as a protected broadcast and allows the
  legacy two-argument registration. `SpecialComponentList.isSystemBroadcastAction(action)` was
  added for the check below.
- **Export flag fallback for virtualised receivers** — in `MethodProxies.RegisterReceiver.call`
  (shared by both `registerReceiver` and `registerReceiverWithFeature`):
  - if every action in the guest's filter is a known system broadcast, the filter is left as-is
    and no flag is injected (the system's protected-broadcast exemption applies);
  - otherwise, on Android 13+ (API 33+), if the guest supplied neither `RECEIVER_EXPORTED` nor
    `RECEIVER_NOT_EXPORTED`, the proxy adds `RECEIVER_NOT_EXPORTED` — or `RECEIVER_EXPORTED` when
    the guest requested `RECEIVER_VISIBLE_TO_INSTANT_APPS`. Flags the guest did supply are
    preserved, and the argument index is derived from the existing per-API indices (index 6 for
    `registerReceiver`, index 8 for `registerReceiverWithFeature` on Android 12+).
  - because all cloned apps and the host share CalcVault's UID, `RECEIVER_NOT_EXPORTED` still
    receives system broadcasts and broadcasts sent by the host/engine or other clones.

No new permissions, manifest flags, SDK bumps, JNI changes, or native-library changes are
involved. No re-clone is needed.

## Verification

| | |
|---|---|
| Package | `io.github.maltsoup.calcvault` |
| Version | `1.1.7` (versionCode 10) |
| Min / target SDK | 26 / 35 |
| Label | `Calculator` |
| APK size | 14,058,086 bytes (~13.41 MiB; minification/resource shrinking still disabled for VirtualApp reflection) |
| APK SHA-256 | `61adfd2d6fceb5dddc1eb14b54a782ada0dbb15c156b4bf54a0180c1f50116b6` |
| Signer certificate SHA-256 | `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427` (same as v1.0.0–v1.1.6) |
| Signer | `CN=CalcVault, OU=Open Source, O=CalcVault, L=Internet, ST=Internet, C=US` (RSA 4096; APK Signature Scheme v2, 1 signer) |
| Native libraries | unchanged from v1.1.3–v1.1.6: `libva++.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64`, NDK r27d, stripped, 16 KB page aligned |
| Checks | **78/78 JVM unit tests pass** across 10 classes; `testDebugUnitTest assembleRelease lintVitalRelease` succeeds; `apksigner verify` passes (v2, 1 signer, expected certificate); `zipalign -c -P 16 4` passes; manifest inspected (`versionCode=10`, `versionName=1.1.7`, same permissions) |
| Not verified | **No on-device or emulator runtime test was performed by the maintainer for v1.1.7**: whether Discord/Cronet now gets past `ProxyChangeListener.start` and whether other cloned apps that register dynamic receivers now launch stay unconfirmed until the user retests. v1.1.6's Connectivity UID rewrite and launcher Home changes likewise remain unconfirmed at runtime. |

## Permissions and manifest

- **No permission or manifest changes** in v1.1.7.
- Permission set remains: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`,
  `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `REORDER_TASKS`, plus AndroidX's
  signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. No dangerous runtime permissions.
- `versionCode` is **10** and `versionName` is **1.1.7**; label remains `Calculator`.
- No changes to vault encryption, PIN/lockout, `FLAG_SECURE`, auto-lock lifecycle, vault formats,
  clone installation/storage, diagnostics format, or `libva++.so`.

## If a cloned app still fails

1. Install v1.1.7 over v1.1.6 (same signing key; vault and clones are kept; no re-clone needed).
2. Launch **Discord** (and any other app that still fails) once from Home or Manage Apps.
3. Return to CalcVault (unlock with your PIN if needed). While the vault is unlocked, a
   **“Cloned app stopped”** or **“Cloned app didn't open”** dialog should appear within a few
   seconds (it also checks on resume). Tap **Copy details**.
   - If it was dismissed or does not appear, open **Settings → Cloned-app diagnostics**, tap the
     newest entry, or tap **Copy reports** (refreshes every 3 seconds; up to 8 entries).
4. Open a GitHub issue and paste the copied report (review it first — it can include paths and
   package names), along with the app name/package name and what you saw on screen.
