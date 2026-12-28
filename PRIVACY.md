# Privacy

CalcVault has two parts with different privacy properties: the **calculator + encrypted vault**
and the **experimental virtual space** for cloned apps.

## Calculator and encrypted vault

- **No data collection.** No accounts, analytics, remote crash reporting, ads or tracking SDKs.
  The calculator and vault code performs no network I/O.
- **Vault files stay encrypted on device.** Images, videos, files, thumbnails, file names and the
  index are stored encrypted (AES-256-GCM) inside the app's private internal storage. Backups and
  device-to-device transfer are disabled.
- **No dangerous runtime permissions.** Vault content is added through the system photo picker or
  the Storage Access Framework. Files are opened in other apps through read-only, time-limited
  `FileProvider` URIs for a decrypted temporary copy in the app cache; those copies are deleted when
  the vault locks (and, for the in-app video player, when playback closes).
- **Removal:** uninstalling CalcVault or clearing its storage deletes the encrypted vault, the
  wrapped key, virtual-space apps and all settings. Without the PIN the vault contents cannot be
  decrypted.
- **Lockout data:** only a failed-attempt counter and cooldown timestamp are stored locally (in app
  preferences) so the 30-second lockout survives a restart.

## Launcher-style Home and external launcher picker

- **No network access of its own.** The built-in Home launcher (rebuilt in v1.1.8 in
  Lawnchair/Launcher3 style with original Material-color gradient wallpapers, swipeable 4×4
  workspace pages, a transparent icon-only five-slot dock for Images/Settings/Manage Apps/
  Videos/Files, a translucent All Apps drawer with a search pill, and floating long-press Home
  options) is original Compose code and reads local state only. It shows no clock widget, weather
  or other online content.
- **Local Home state stays on device.** The preferred external launcher package name, theme choice,
  cloned-app last-launch record (`filesDir/cloned-app-last-launch.txt`), the diagnostics dismissed
  marker (`cloned_app_diagnostics` preferences) and the vault launcher's local Home state
  (`vault_launcher` preferences: `hidden_home_packages` for icons removed from Home,
  `wallpaper_id` for the chosen gradient wallpaper, and `add_new_to_home` for whether newly cloned
  apps are added to Home) are kept in app-private storage, outside the encrypted vault and not
  encrypted by the PIN.
- **Installed launchers stay on device.** To populate the Launcher card in **Settings**, CalcVault
  asks Android for apps that declare a `HOME` activity (a `<queries>` entry for `MAIN`/`HOME`).
  Launcher labels and icons come from the phone's PackageManager; nothing is uploaded.
- **Opening a launcher:** CalcVault asks Android to start the launcher package you choose. That
  launcher runs as its own app with its own permissions and privacy practices, and Calculator goes
  to the background (so the vault locks). **Default home settings** opens Android's own Home
  settings screen.
- **Optional Lawnchair link:** if Lawnchair is not installed, **Get Lawnchair** opens
  `https://github.com/LawnchairLauncher/lawnchair/releases/latest` in your browser. CalcVault sends
  no data with that link and makes no network request itself. CalcVault does not bundle the
  Lawnchair app or copy any Lawnchair, Launcher3, launcher, calculator or reference-app assets or
  code; its built-in Home is an original Compose implementation modeled on Lawnchair/Launcher3
  behavior.

## Cloned-app diagnostics (local only, updated in v1.1.5)

- **What is recorded.** When a cloned app's stub process throws an uncaught Java exception, the
  engine writes a bounded text report (at most 48K characters; newest 8 files kept, including
  launch-failure reports, in CalcVault's private `filesDir/guest-crashes/` directory) before the
  process exits. It contains the timestamp, kind (`crash` or `launch`), guest package name, guest
  process/thread name, host stub process name, device manufacturer/model, Android API/ABI, host
  CalcVault version, guest target SDK, base/split/native-library paths and the Java stack trace.
  Since v1.1.5 engine-side launch failures (for example the virtual space could not start an app)
  are stored in the same directory as `Kind: launch` reports with the host process, host version,
  Android/device line, guest label, recorded launch time when available, summary and error text.
- **Android exit reasons (API 30+).** On Android 11 and newer CalcVault also asks Android for the
  historical exit reasons of its own `:` processes, including guest stub processes (`:p0`, `:p1`, …)
  and the `:x` engine process (labelled “engine process”). Since v1.1.5 the failure reasons kept
  are Java crash, native crash (with signal/status and a tombstone if the system kept one), ANR,
  initialization failure, excessive resource usage, dependency died, unknown/other, fatal signals
  other than SIGKILL (9) and SIGTERM (15), and non-zero `EXIT_SELF` exit codes. Normal
  user/package/freezer stops and low-memory kills are excluded. Where Android provides an ANR or
  native tombstone trace, CalcVault reads at most 24KB of it; otherwise only the exit reason,
  status and description are shown. Android 10 and older have no exit-reason history.
- **When it is checked.** Since v1.1.5 the vault polls local diagnostics every 2 seconds while
  unlocked and on resume, and **Settings → Cloned-app diagnostics** refreshes every 3 seconds
  (showing up to 8 entries). All parsing, file reads and Android exit-reason queries stay on the
  device; nothing is sent over the network.
- **Last-launch attribution.** The time, package name and label of the last cloned app you opened
  are stored locally so a later failure can be attributed to that app. Java and launch reports
  carry their own package name; system exit reasons are only matched approximately (within
  5 seconds before to 24 hours after the last launch).
- **Nothing is uploaded.** There is no crash-reporting SDK and no automatic transmission. Reports
  stay in CalcVault's private app storage until you tap **Clear** in **Settings → Cloned-app
  diagnostics** (which deletes the report files and the dismissed marker) or clear app data /
  uninstall CalcVault. Text goes to the system clipboard only when you tap **Copy details** /
  **Copy reports** (or the Settings copy button); only then can it leave the app if you paste it
  somewhere yourself. Reports may contain sensitive details such as app package names, file paths,
  memory addresses or exception messages — review before sharing.
- **Dismissal marker.** The highest report timestamp you have dismissed or copied is stored as
  `seen_until_ms` in app-private SharedPreferences so the same failure dialog is not shown
  repeatedly.

## Virtual space (optional, Manage Apps)

- **Cloned apps are not encrypted by the vault PIN.** Their APKs and app data (databases, caches,
  downloaded files, login state) are kept in CalcVault's private app storage so other apps cannot
  normally read them, but they are not covered by the encrypted vault.
- **The app declares network and system permissions for cloned apps.** The manifest requests
  `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_DATA_SYNC` and (since v1.1.5) the normal install-time `REORDER_TASKS`
  permission, plus AndroidX's signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. Cloned
  apps run under CalcVault's UID and inherit these permissions, so apps you clone can access the
  network (including plain HTTP) and hold wake locks; `REORDER_TASKS` lets the engine bring an
  existing cloned-app task to the front (Android 16 rejects `moveTaskToFront` without it).
  CalcVault itself does not use the network; there is no per-app network blocking.
- **Manifest flags.** `android:usesCleartextTraffic="true"` lets cloned apps use plain HTTP;
  `android:largeHeap="true"` (v1.1.4) lets cloned apps that request a large heap use the larger
  host heap ceiling on Android. Neither grants any additional permission.
- **No dangerous runtime permissions are requested** (camera, microphone, location, contacts,
  storage, SMS, call log, etc.). Cloned apps asking for them are denied and may not work fully.
- **Package visibility:** `<queries>` entries for `MAIN`/`LAUNCHER` and `MAIN`/`HOME` intents let
  the Manage Apps manager list launchable apps you may want to clone and let the Settings launcher
  card list installed home launchers. Installed-app discovery is not uploaded anywhere; the list
  stays on the device.
- **Choosing an APK file:** the system file picker is used to pick an APK; the chosen file is
  copied into CalcVault's cache (`cacheDir/virtual_import/`) and deleted after installation. The
  installed copy stays in CalcVault's private storage until you remove the app or uninstall
  CalcVault.
- **Running cloned apps:** whatever a cloned app sends over the network, or shares with other apps
  on the device, is that app's behaviour under CalcVault's UID. CalcVault itself has no telemetry
  and does not transmit app lists, usage data, vault metadata or cloned-app diagnostics.
- **Third-party engine:** the virtual space is powered by a modified copy of the open-source
  VirtualApp fork (Apache-2.0, see `NOTICE` and `virtualapp/README.md`). No ad, analytics or
  tracking SDKs are included.

## What leaves the app

- Vault files you explicitly open in another app (temporary decrypted copy).
- APK files you explicitly choose to install into the virtual space (read from the picker and
  copied into CalcVault only).
- Network traffic generated by cloned apps at their own initiative, using the network permission
  CalcVault declares for them.
- A launcher you explicitly open, Android's Home settings screen, or—only when you tap
  **Get Lawnchair**—the Lawnchair releases page loaded by your browser.
- Cloned-app diagnostic reports or stack traces only if you copy them and paste them somewhere
  yourself; CalcVault never uploads them.

Questions or concerns: open an issue at
<https://github.com/maltsoup/calcvault/issues> (do not include secrets, vault data or unreviewed
diagnostic reports).
