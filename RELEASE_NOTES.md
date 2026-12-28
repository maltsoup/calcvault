# CalcVault v1.1.8 — Lawnchair/Launcher3-style Home rebuild

This release rebuilds CalcVault's built-in **Home** launcher in Compose so it looks and behaves
much more like Lawnchair/Launcher3, instead of the pill-dock/handle/badge layout from v1.1.6. It
also includes the **v1.1.7 Android 14–16 dynamic broadcast receiver fix** for cloned apps (the
Discord/Cronet `registerReceiver` crash).

> **Reality check before installing.** v1.1.8 was built and checked locally with compilation,
> **78 passing JVM unit tests**, and APK/manifest/signature inspection only — **no device or
> emulator run was performed by the maintainer**. The rebuilt Home has therefore not been visually
> verified on a phone, and v1.1.7's receiver fix has still not been confirmed on the user's device.
> If the layout or a cloned app still misbehaves, please open a GitHub issue with a screenshot or
> the copied diagnostic report — see [“If a cloned app still fails”](#if-a-cloned-app-still-fails).

## What changed

### Built-in Home rebuilt in Lawnchair/Launcher3 style

- **Full-screen wallpaper, clean 4×4 workspace** — the wallpaper now runs behind the whole Home
  screen. The workspace is a four-column, four-row grid for cloned app icons, evenly spread across
  the available height; there is still no clock or search widget. With no cloned apps, a quiet
  caption over the wallpaper points to Manage Apps instead of a large hint card.
- **Transparent icon-only five-slot dock** — the translucent pill background, count badges and
  circular up-arrow handle are gone. The dock now holds **Images**, **Settings**, **Manage Apps**,
  **Videos** and **Files** as five equal icon slots with **labels hidden**, in the style of
  Lawnchair's hotseat. **Manage Apps** moved from the workspace into the centre dock slot, so the
  built-in destinations are one tap away on every workspace page.
- **Page indicator above the dock** — appears only when there is more than one workspace page,
  as a short pill for the active page and small dots for the others.
- **All Apps drawer** — opened by swiping up anywhere on Home (workspace **or** dock). It shows a
  translucent scrim over the wallpaper, a rounded pill search field, and a 4-column grid listing
  the built-in vault apps (Images, Videos, Files, Manage Apps, Settings) first and then every
  cloned app. Search remains case-insensitive over labels, app ids and package names. Pull down
  past the top of the grid or press Back to close.
- **Floating long-press Home options** — long-pressing empty Home opens a floating rounded panel
  with **Wallpapers**, **Home settings** and **Lock vault**. Wallpapers opens a full-screen
  two-column picker (Material You, Dawn, Mist, Terra — the same four original gradient
  wallpapers). Home settings opens a full-screen page with the **Add new cloned apps to Home**
  switch, **Restore hidden icons to Home**, the current layout description and a shortcut to
  launcher settings.
- **Icon long-press menu and App info** — long-press menus now use a rounded floating surface with
  Open, Remove from Home / Add to Home (cloned apps only) and App info, plus a subtle launching
  spinner on the icon while a cloned app starts.
- **White system-bar icons on Home** — because the wallpapers are dark, status-bar and
  navigation-bar icons are forced light/white on Home, then restored to the normal theme-based
  appearance on detail screens and in the calculator.
- **No new permissions, native changes or storage changes** — existing hidden-from-Home packages,
  selected wallpaper and Add-new-to-Home preference are kept. No re-clone or data migration is
  needed; install v1.1.8 over v1.1.7 (or v1.1.6, which also picks up the v1.1.7 receiver fix).

### Launcher model and test updates

- `LAUNCHER_DOCK_SLOTS` is now five non-null `VaultLauncherApp` entries
  (`IMAGES, SETTINGS, CLONED_APPS, VIDEOS, FILES`) and `LAUNCHER_DOCK_APPS` matches it exactly.
- `buildLauncherPages` now pages through cloned apps only; an empty Home still returns one blank
  page so the pager and page indicator behave correctly. `LAUNCHER_ROWS = 4` was added alongside
  the 4 × 4 capacity constants.
- `LauncherModelTest` was updated for the new dock/workspace layout (still 11 launcher tests; 78
  JVM tests in total across 10 classes).

### Honest scope and Lawnchair non-affiliation

- No Lawnchair, AOSP Launcher3 or reference-app code, resources, icons or assets are copied or
  bundled. The Home screen is original Kotlin/Compose code modeled on the open-source behavior and
  look of Lawnchair/Launcher3; Lawnchair is mentioned only as an open-source reference and as an
  optional external launcher that Settings can detect and open if you install it yourself.
- CalcVault's Home is still **not** an Android `HOME` activity (it cannot be set as the phone's
  default launcher). **Drag-and-drop icon repositioning, folders, app widgets, icon packs and
  notification dots are not implemented yet**; this release brings the visual layout, dock, All
  Apps drawer, search, wallpapers and long-press flows much closer to Lawnchair, not the full
  Launcher3 feature set.

## Verification

| | |
|---|---|
| Package | `io.github.maltsoup.calcvault` |
| Version | `1.1.8` (versionCode 11) |
| Min / target SDK | 26 / 35 |
| Label | `Calculator` |
| APK size | 14,058,086 bytes (~13.41 MiB; minification/resource shrinking still disabled for VirtualApp reflection) |
| APK SHA-256 | `bccaf39e7d9969a1307432e55be08ba6dade9a24d57824ffba263acbca0e26c9` |
| Signer certificate SHA-256 | `0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427` (same as v1.0.0–v1.1.7) |
| Signer | `CN=CalcVault, OU=Open Source, O=CalcVault, L=Internet, ST=Internet, C=US` (RSA 4096; APK Signature Scheme v2, 1 signer) |
| Native libraries | unchanged from v1.1.3–v1.1.7: `libva++.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64`, NDK r27d, stripped, 16 KB page aligned |
| Checks | **78/78 JVM unit tests pass** across 10 classes; `testDebugUnitTest assembleRelease lintVitalRelease` succeeds; `apksigner verify` passes (v2, 1 signer, expected certificate); `zipalign -c -P 16 4` passes; APK badging inspected (`versionCode=11`, `versionName=1.1.8`, label `Calculator`, same permissions) |
| Not verified | **No on-device or emulator runtime test was performed by the maintainer for v1.1.8**: launcher layout, dock, All Apps swipe/search, white system-bar icons, wallpaper/settings overlays and edge-to-edge insets are unverified on a device. v1.1.7's dynamic-receiver fix and v1.1.6's connectivity UID rewrite also remain unconfirmed on the user's device. |

## Permissions and manifest

- **No permission or manifest changes** in v1.1.8 (same as v1.1.7).
- Permission set remains: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`,
  `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `REORDER_TASKS`, plus AndroidX's
  signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. No dangerous runtime permissions.
- `versionCode` is **11** and `versionName` is **1.1.8**; label remains `Calculator`.
- No changes to vault encryption, PIN/lockout, `FLAG_SECURE`, auto-lock lifecycle, vault formats,
  clone installation/storage, diagnostics format, or `libva++.so`.

## v1.1.7 receiver fix included

If you are upgrading from v1.1.6, this release also contains v1.1.7's fix for the Android 16
`SecurityException: One of RECEIVER_EXPORTED or RECEIVER_NOT_EXPORTED should be specified…`
crash captured from Discord/Cronet:

- `android.intent.action.PROXY_CHANGE` is passed through as a protected system broadcast instead
  of being rewritten to `_VA_protected_*`.
- On Android 13+, dynamic receivers registered with a non-system filter and no explicit export
  flag get `RECEIVER_NOT_EXPORTED` (or `RECEIVER_EXPORTED` when the guest requested
  `RECEIVER_VISIBLE_TO_INSTANT_APPS`). This applies to both `registerReceiver` and
  `registerReceiverWithFeature`.

## If a cloned app still fails

1. Install v1.1.8 over v1.1.7/v1.1.6 (same signing key; vault and clones are kept; no re-clone
   needed).
2. Launch **Discord** (and any other app that still fails) once from Home, All Apps or Manage
   Apps.
3. Return to CalcVault (unlock with your PIN if needed). While the vault is unlocked, a
   **“Cloned app stopped”** or **“Cloned app didn't open”** dialog should appear within a few
   seconds (it also checks on resume). Tap **Copy details**.
   - If it was dismissed or does not appear, open **Settings → Cloned-app diagnostics**, tap the
     newest entry, or tap **Copy reports** (refreshes every 3 seconds; up to 8 entries).
4. Open a GitHub issue and paste the copied report (review it first — it can include paths and
   package names), along with the app name/package name and what you saw on screen (attach a
   screenshot of the rebuilt Home too if the layout looks wrong).
