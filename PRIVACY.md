# Privacy

CalcVault is offline by construction.

- **No data collection.** The app has no accounts, no analytics, no crash reporting, no ads and no
  third-party tracking SDKs. Nothing is transmitted anywhere.
- **No network capability.** The app does not request the `INTERNET` permission, and the manifest
  disables cleartext traffic. It cannot send or fetch data.
- **Local storage only.** Photos, videos, files, thumbnails, file names and the index are stored
  encrypted inside the app's private internal storage. Backups and device-to-device transfer are
  disabled.
- **No runtime permissions.** Content is added through the system photo picker or the Storage
  Access Framework, and files are opened in other apps through read-only, time-limited
  `FileProvider` URIs for a decrypted temporary copy in the app cache. Those copies are deleted
  when the vault locks (and, for the in-app video player, when playback closes).
- **What leaves the app:** only what you explicitly share by opening a file with another app, plus
  the temporary decrypted cache copy that the receiving app may keep. That receiving app's privacy
  practices apply to it.
- **Removal:** uninstalling the app or clearing its storage deletes the encrypted vault, the wrapped
  key and all settings. Without the PIN the contents cannot be decrypted.
- **Lockout data:** only a failed-attempt counter and cooldown timestamp are stored locally (in app
  preferences) so the 30-second lockout survives a restart.

Questions or concerns: open an issue at
<https://github.com/maltsoup/calcvault/issues> (do not include secrets or vault data).
