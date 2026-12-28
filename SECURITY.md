# Security Policy

## Reporting a vulnerability

Please report security issues privately through **GitHub Security Advisories**:
<https://github.com/maltsoup/calcvault/security/advisories/new>

Do not open a public issue for a vulnerability, and never attach real vault data, PINs or keystore
material. Include the app version, Android version/device (or emulator image), reproduction steps
and impact. You can expect an acknowledgement within a few days.

There is no bug bounty. Credit will be given in the advisory and release notes unless you prefer
to stay anonymous.

## Supported versions

| Version | Supported |
|---|---|
| 1.1.x | Yes (virtual space is experimental) |
| 1.0.x | No |
| Older | No |

## Scope and design summary

In scope:
- Cryptographic design and implementation (`VaultCrypto`, `VaultRepository`): key wrapping, PIN
  verification, AES-GCM streaming, encrypted index, key zeroization and lock race conditions.
- Lock-screen/calculator-facade bypasses: unlocking without the PIN, surviving lockout, auto-lock
  failures, PIN disclosure in recents/screenshots, temp-file cleanup.
- FileProvider URI exposure, backup/data-extraction leakage, unexpected permissions.
- Vault-side changes that leak vault contents or bypass `FLAG_SECURE`/auto-lock.
- Cloned-app diagnostics: unexpected network transmission, or exposure to other apps before the
  user explicitly copies a report. (Diagnostic files are app-private, unencrypted, and outside the
  vault PIN boundary; the user's own clipboard sharing is expected.)

Out of scope / known limitations (documented in the README):
- An attacker who knows the PIN can open the vault.
- Rooted, compromised or malware-infected devices can inspect app memory while unlocked.
- External apps you choose to open a file with receive the decrypted content you shared.
- Flash storage does not guarantee physical erasure of deleted ciphertext.
- The JVM does not provide formal memory-erasure guarantees; zeroization is best-effort.
- Physical coercion or PIN reuse across services.
- **Virtual space (experimental):** cloned-app data, the bundled Lawnchair APK copy and its
  virtual-space data, and local cloned-app diagnostics (crash/exit reports, last-launch record,
  dismissed marker) are *not* encrypted by the vault PIN, and the VirtualApp engine is not a
  hardened security boundary against malicious apps. The guest Lawnchair launcher runs inside that
  virtual space under CalcVault's UID, and its experimental `LauncherApps`/`UserManager`/
  `AppWidgetManager` stubs and hidden-API reflection are unverified on hardware. Bugs in the
  third-party engine (hidden-API bypass, component/file-path remapping, foreground service, etc.)
  should be reported upstream and are accepted here on a best-effort basis. Reports about cloned
  apps or the guest launcher refusing to run, crashing, appearing in recents, or lacking hardware
  or undeclared permissions are expected limitations of this beta, not vault security issues.
- **Local diagnostics can contain sensitive text.** Stack traces, launch-failure messages, ANR
  traces or native tombstones may include app package names, file paths, memory addresses or
  exception messages. They stay in app-private storage and are never uploaded by CalcVault; if you
  paste a copied report into a public issue, review and redact it first. On Android 10 and older
  only engine-captured Java uncaught-exception and launch-failure reports exist; on Android 11+
  exit reasons come from the platform's `getHistoricalProcessExitReasons` API for CalcVault's own
  stub processes and `:x` engine process.
- Manifest permissions `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`,
  `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` and (since v1.1.5) the normal install-time
  `REORDER_TASKS` are deliberately declared for cloned apps; network use by cloned apps and the
  guest Lawnchair is expected behaviour. `REORDER_TASKS` only allows task reordering (bringing an
  existing cloned-app task to the front); the engine also skips or safely catches reorder
  failures. Since v1.1.9 the manifest also declares the normal install-time permissions needed so
  system services called through CalcVault's UID do not throw `SecurityException` inside cloned
  apps or the guest launcher (for example `VIBRATE`, `MODIFY_AUDIO_SETTINGS`,
  `CHANGE_NETWORK_STATE`/`CHANGE_WIFI_STATE`/`CHANGE_WIFI_MULTICAST_STATE`,
  `ACCESS_NOTIFICATION_POLICY`, `DISABLE_KEYGUARD`, `READ_BASIC_PHONE_STATE`, `MANAGE_OWN_CALLS`,
  wallpaper/sync/alarm/biometric normal permissions, and `BLUETOOTH`/`BLUETOOTH_ADMIN` capped at
  Android 11). These require no runtime prompt and do not grant access to camera, microphone,
  location, contacts, calendar, phone, SMS, media/storage, notifications, all-packages visibility,
  overlay, external-storage management, system settings or exact alarms;
  `ManifestPermissionsTest` enforces that dangerous runtime/special permissions stay
  undeclared. `usesCleartextTraffic="true"` and `largeHeap="true"` are manifest flags, not
  permissions.
- **Bundled Lawnchair guest (since v1.1.9):** the official unmodified Lawnchair v15.0.0-beta3.0
  APK (Apache-2.0) is verified by size/SHA-256 before being copied into CalcVault's private
  storage and installed as a virtual-space guest. The six synthetic vault shortcuts are
  `exported="false"`, `noHistory=true`, `excludeFromRecents=true` trampoline activities with no
  intent filters; they are reachable only through the engine's guest `LauncherApps` stub and hand
  off to `singleTop` `MainActivity` with a target extra that is stripped immediately. Vault access
  still requires the PIN because the vault locks whenever the guest launcher is in the foreground.
  Recents/task visibility of the guest launcher and cloned apps is a known limitation; they are
  not covered by the host vault's `FLAG_SECURE`.
- **Connectivity UID rewrite (since v1.1.6):** for `getNetworkInfoForUid`,
  `getActiveNetworkForUid` and `getActiveNetworkInfoForUid`, the engine replaces a guest app's
  virtual UID argument with CalcVault's real host UID so Android 16's ConnectivityService accepts
  the call (fixing a Discord/Cronet crash). Cloned apps already run under CalcVault's UID and
  network permissions, so this does not grant additional access; it only makes the UID argument
  match the actual binder caller.
- **Dynamic receiver export flag fallback (since v1.1.7):** on Android 13+, when a cloned app
  registers a non-system broadcast receiver without `RECEIVER_EXPORTED` / `RECEIVER_NOT_EXPORTED`,
  the engine adds `RECEIVER_NOT_EXPORTED` (or `RECEIVER_EXPORTED` if the guest requested
  `RECEIVER_VISIBLE_TO_INSTANT_APPS`) so Android 14+ accepts the registration. This keeps guest
  receivers unexported unless the guest asked to export them; all clones and the host share
  CalcVault's UID. `android.intent.action.PROXY_CHANGE` is passed through as a protected system
  broadcast instead of being rewritten.

## Release verification

Every release APK is signed with the project's release key. The certificate SHA-256 and APK
SHA-256 are published in the release notes. Verify before installing:

```bash
sha256sum -c SHA256SUMS.txt
apksigner verify --print-certs app-release.apk
```

Signing keys and `keystore.properties` are never committed to the repository. If you lose access
to a release built from this repo, prefer building from source or opening an issue.
