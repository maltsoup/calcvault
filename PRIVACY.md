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

## Bundled Lawnchair guest Home

- **What is bundled.** Since v1.1.9 CalcVault includes the official, unmodified Lawnchair
  v15.0.0-beta3.0 release APK (`app.lawnchair`, Apache-2.0) as an app asset, together with
  Lawnchair's `LICENSE.txt`, `NOTICE.txt` and `SHA256SUMS.txt`. Lawnchair is an independent project
  and is not affiliated with CalcVault.
- **How it runs.** Opening the vault Home copies the asset into CalcVault's private
  `filesDir/lawnchair/` after checking its size and SHA-256, installs it into the virtual space,
  and launches it as a guest `HOME` activity. The guest launcher, its data and the copied APK are
  stored in CalcVault's private app storage **unencrypted** (protected by Android app sandboxing,
  not by the vault PIN). CalcVault makes no network request to obtain or verify it.
- **What the guest launcher can see.** CalcVault's virtual-space engine substitutes stubbed
  `LauncherApps`, `UserManager` and `AppWidgetManager` responses inside the guest process. The
  guest launcher is shown only cloned apps and six synthetic vault shortcuts (Images, Videos,
  Files, Manage Apps, Settings, Calculator) backed by private, non-exported trampoline activities;
  it is not given the phone's normal app list. Those trampolines are discovered only through the
  engine's stub and hand over to `MainActivity` with a target extra that is consumed immediately.
- **Locking and shortcuts.** Launching Lawnchair stops `MainActivity` and locks the vault. Tapping
  a vault shortcut returns to CalcVault locked; the requested screen opens only after the PIN is
  entered. The Calculator shortcut also clears the calculator's previous expression after unlock.
- **System Home settings.** The Settings card can open Android's own Home settings screen for the
  phone's real launcher. CalcVault does not install Lawnchair on the phone, does not replace the
  phone's system Home, and no longer lists or launches arbitrary external launchers.
- **No online content from CalcVault.** CalcVault itself adds no clock, weather or other online
  content; any network use by the guest Lawnchair or cloned apps is their own behavior under
  CalcVault's declared network permissions.

## Cloned-app diagnostics (local only, updated in v1.1.5)

- **What is recorded.** When a cloned app's (or the guest Lawnchair's) stub process throws an
  uncaught Java exception, the engine writes a bounded text report (at most 48K characters; newest
  8 files kept, including launch-failure reports, in CalcVault's private `filesDir/guest-crashes/`
  directory) before the process exits. It contains the timestamp, kind (`crash` or `launch`), guest
  package name, guest process/thread name, host stub process name, device manufacturer/model,
  Android API/ABI, host CalcVault version, guest target SDK, base/split/native-library paths and
  the Java stack trace. Since v1.1.5 engine-side launch failures (for example the virtual space
  could not start an app or the bundled Lawnchair) are stored in the same directory as
  `Kind: launch` reports with the host process, host version, Android/device line, guest label,
  recorded launch time when available, summary and error text.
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
- **Last-launch attribution.** The time, package name and label of the last cloned app or bundled
  Lawnchair guest Home you opened are stored locally so a later failure can be attributed to it.
  Java and launch reports carry their own package name; system exit reasons are only matched
  approximately (within 5 seconds before to 24 hours after the last launch).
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
- **The app declares network and normal install-time permissions for cloned apps and the guest
  Lawnchair.** The manifest requests `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`,
  `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` and (since v1.1.5) the normal
  install-time `REORDER_TASKS` permission, plus AndroidX's signature-level
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. Since v1.1.9 it also declares the normal
  install-time permissions system services check against CalcVault's UID: `VIBRATE`,
  `MODIFY_AUDIO_SETTINGS`, `CHANGE_NETWORK_STATE`, `CHANGE_WIFI_STATE`,
  `CHANGE_WIFI_MULTICAST_STATE`, `ACCESS_LOCATION_EXTRA_COMMANDS` (extra-command API only, not
  location data), `ACCESS_NOTIFICATION_POLICY`, `DISABLE_KEYGUARD`, `BROADCAST_STICKY`,
  `EXPAND_STATUS_BAR`, `GET_PACKAGE_SIZE`, `GET_TASKS`, `KILL_BACKGROUND_PROCESSES`,
  `READ_BASIC_PHONE_STATE`, `MANAGE_OWN_CALLS`, `READ_INSTALL_SESSIONS`,
  `REQUEST_DELETE_PACKAGES`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `RUN_USER_INITIATED_JOBS`,
  `REQUEST_PASSWORD_COMPLEXITY`, `SET_WALLPAPER`, `SET_WALLPAPER_HINTS`, `READ_SYNC_SETTINGS`,
  `WRITE_SYNC_SETTINGS`, `READ_SYNC_STATS`, `com.android.alarm.permission.SET_ALARM`,
  `USE_FINGERPRINT`, `USE_BIOMETRIC`, and `BLUETOOTH`/`BLUETOOTH_ADMIN` capped at
  `maxSdkVersion="30"`. Cloned apps and the guest launcher run under CalcVault's UID and inherit
  these normal permissions, so they can access the network (including plain HTTP), hold wake locks,
  vibrate and perform the listed normal operations; there is no per-app network blocking.
  CalcVault itself does not use the network.
- **Manifest flags.** `android:usesCleartextTraffic="true"` lets cloned apps and the guest launcher
  use plain HTTP; `android:largeHeap="true"` (v1.1.4) lets cloned apps that request a large heap
  use the larger host heap ceiling on Android. Neither grants any additional permission.
- **No dangerous runtime or special permissions are requested** (camera, microphone, precise or
  coarse location, contacts, calendar, phone/SMS/call log, media/storage, `POST_NOTIFICATIONS`,
  `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`, `MANAGE_EXTERNAL_STORAGE`, `WRITE_SETTINGS`,
  `SCHEDULE_EXACT_ALARM`, Android 12+ Bluetooth runtime permissions, etc.). Cloned apps and the
  guest Lawnchair asking for them are denied and may not work fully; there are no runtime
  permission prompts.
- **Package visibility:** `<queries>` entries for `MAIN`/`LAUNCHER` and `MAIN`/`HOME` intents let
  the Manage Apps manager list launchable phone apps you may want to clone;
  `QUERY_ALL_PACKAGES` is not requested. The guest Lawnchair does not receive this list: the
  engine's `LauncherApps` stub exposes only cloned virtual apps and the six synthetic vault
  shortcuts. Installed-app discovery is not uploaded anywhere; the list stays on the device.
- **Recents and tasks.** Cloned apps and the bundled Lawnchair guest Home run in their own Android
  tasks and may appear in the system recents screen while in use. The host vault enables
  `FLAG_SECURE` while unlocked, but the guest launcher and cloned apps follow their own screen and
  recents behavior.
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
- Android's system Home settings screen, if you open it from **Settings**.
- Cloned-app diagnostic reports or stack traces only if you copy them and paste them somewhere
  yourself; CalcVault never uploads them.
- The bundled Lawnchair APK and its license/NOTICE assets are read from CalcVault's own assets and
  never downloaded; no browser link to Lawnchair is opened by CalcVault.

Questions or concerns: open an issue at
<https://github.com/maltsoup/calcvault/issues> (do not include secrets, vault data or unreviewed
diagnostic reports).
