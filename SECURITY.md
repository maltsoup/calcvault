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
| 1.0.x | Yes |
| Older | No |

## Scope and design summary

In scope:
- Cryptographic design and implementation (`VaultCrypto`, `VaultRepository`): key wrapping, PIN
  verification, AES-GCM streaming, encrypted index, key zeroization and lock race conditions.
- Lock-screen/calculator-facade bypasses: unlocking without the PIN, surviving lockout, auto-lock
  failures, PIN disclosure in recents/screenshots, temp-file cleanup.
- FileProvider URI exposure, backup/data-extraction leakage, unexpected permissions.

Out of scope / known limitations (documented in the README):
- An attacker who knows the PIN can open the vault.
- Rooted, compromised or malware-infected devices can inspect app memory while unlocked.
- External apps you choose to open a file with receive the decrypted content you shared.
- Flash storage does not guarantee physical erasure of deleted ciphertext.
- The JVM does not provide formal memory-erasure guarantees; zeroization is best-effort.
- Physical coercion or PIN reuse across services.

## Release verification

Every release APK is signed with the project's release key. The certificate SHA-256 and APK
SHA-256 are published in the release notes. Verify before installing:

```bash
sha256sum -c SHA256SUMS.txt
apksigner verify --print-certs app-release.apk
```

Signing keys and `keystore.properties` are never committed to the repository. If you lose access
to a release built from this repo, prefer building from source or opening an issue.
