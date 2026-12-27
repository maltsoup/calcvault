# Releasing CalcVault

Release APKs are built locally with a private keystore that is **never committed**. The release
workflow here uses the project key (certificate SHA-256
`0751437048b8b803e717ded532998ca986cf33b0322b450b1f441b6eac529427`); whoever holds the matching
keystore is the only one who can publish updates for existing installs.

## One-time setup

Requirements: JDK 17+ (includes `keytool`), Android SDK with platform 35 and build-tools 35.0.0.

```bash
# From the repository root
./scripts/generate-keystore.sh
```

This creates:

- `keystore/calcvault-release.jks` — back this up safely; you need it for every future update
- `keystore.properties` — random passwords referenced by `app/build.gradle.kts`

Both paths are git-ignored (see `.gitignore`). Never commit, paste or upload them.

A ready-to-use workflow template lives in `ci/android.yml`: it runs unit tests and builds a debug
APK. It is kept outside `.github/workflows/` because the token used for the first release lacked
GitHub's `workflow` scope; copy it into `.github/workflows/android.yml` from an account or token
with that scope to activate CI. CI does not sign releases. If you want CI-signed releases later,
store the keystore as base64 in an encrypted secret and fail the workflow when it is absent.

## Build a signed release

```bash
./gradlew clean testDebugUnitTest assembleRelease
```

The signed, R8-minified APK is written to `app/build/outputs/apk/release/app-release.apk`.

Verify it:

```bash
BT="$ANDROID_HOME/build-tools/35.0.0"
"$BT/apksigner" verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
"$BT/aapt2" dump badging app/build/outputs/apk/release/app-release.apk | grep -E '^(package|minSdkVersion|targetSdkVersion|uses-permission)'
"$BT/aapt2" dump permissions app/build/outputs/apk/release/app-release.apk
sha256sum app/build/outputs/apk/release/app-release.apk
```

Expected:

- `apksigner` reports `Verifies` with `CN=CalcVault, OU=Open Source, O=CalcVault, ...` and one signer.
- No runtime permissions and no `android.permission.INTERNET`; only the AndroidX-generated
  signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` appears.
- `allowBackup=false`, `usesCleartextTraffic=false`, only `MainActivity` is exported besides
  AndroidX's internal components, `FileProvider` is `exported=false`.

## Publish a GitHub release

1. Bump `versionCode` / `versionName` in `app/build.gradle.kts`.
2. Write the release notes (use `RELEASE_NOTES.md` as the template) and include the APK SHA-256,
   size and signer certificate SHA-256.
3. Create the tag and release, attaching the APK and checksums:

   ```bash
   APK=app/build/outputs/apk/release/app-release.apk
   cp "$APK" /tmp/app-release.apk
   (cd /tmp && sha256sum app-release.apk > SHA256SUMS.txt)

   git tag -a vX.Y.Z -m "CalcVault vX.Y.Z"
   git push origin main vX.Y.Z

   gh release create vX.Y.Z /tmp/app-release.apk /tmp/SHA256SUMS.txt \
     --title "CalcVault vX.Y.Z" --notes-file RELEASE_NOTES.md
   ```

   Without the `gh` CLI, use the GitHub REST API:
   `POST /repos/maltsoup/calcvault/releases` then
   `POST https://uploads.github.com/repos/maltsoup/calcvault/releases/<id>/assets?name=...`
   with `Authorization: Bearer <token>`.

4. Download the published assets from the release page and verify the published hash and
   `apksigner` output before announcing.

## Key hygiene

- Keep `keystore/` and `keystore.properties` out of git, issues, screenshots and chats.
- If the key is lost or compromised, existing installs cannot be updated in place; publish a new
  application ID or clearly warn users to reinstall (which wipes the vault).
- Never upload the original bundled keystore from any other app, and never ship raw vault data.
