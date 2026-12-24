# Debug signing key

This folder intentionally contains the public Android debug key. It is committed
so every debug build has the same signature and does not depend on a developer's
home directory.

> [!WARNING]
> This key is for **debug builds only**. It uses the well-known Android debug
> password and must never sign a release APK. Release signing credentials stay
> outside the repository and are never committed.

We're sorry about v2.0.0: it was signed with a debug key that was never
backed up, and that key is lost. This key is backed up now — it is committed
in this repository on purpose (yes, the debug key is in the repo), its
checksum sits beside it, and `app/build.gradle.kts` signs the `debug` build
type with it, so debug builds never depend on a developer's home directory
again. Release signing still uses a separate private key outside the repo.

## Files

| File | Purpose |
| --- | --- |
| `debug.keystore` | PKCS#12 keystore used by the `debug` build type |
| `debug.keystore.sha256` | SHA-256 checksum of `debug.keystore` |

## Credentials

These are the standard Android debug values and are intentionally public:

- Keystore password: `android`
- Key alias: `androiddebugkey`
- Key password: `android`

## Checksums and fingerprints

- Keystore SHA-256:
  `79cf5de31add5ea94f657a41d5806942307f8dfe56dfdfbc42ec6165eee28b82`
- Certificate SHA-256:
  `5F:D2:A8:F5:36:59:93:69:C2:70:F2:DF:C0:1D:57:F0:CC:EB:15:FB:05:D8:3D:63:83:0A:A8:00:10:BB:C3:6F`
- Certificate SHA-1:
  `23:2A:32:C5:6E:C3:EA:BE:B1:58:A2:69:62:14:71:3B:54:75:5A:C6`
- Certificate owner: `C=US, O=Android, CN=Android Debug`
- Key algorithm: RSA 2048-bit, SHA256withRSA
- Valid from 2026-12-12 to 2056-12-04

The debug APK built from this key has certificate SHA-256
`5fd2a8f536599369c270f2dfc01d57f0cceb15fb05d83d63830aa80010bbc36f`.

## Verify the key

From the repository root:

```bash
cd keystore
sha256sum -c debug.keystore.sha256
keytool -list -v \
  -keystore debug.keystore \
  -storepass android \
  -alias androiddebugkey
```

## Build with this key

`app/build.gradle.kts` assigns `keystore/debug.keystore` to the `debug` build
type, so no setup is needed:

```bash
./gradlew assembleDebug
```

The resulting APK is `app/build/outputs/apk/debug/app-debug.apk`. Its signature
can be checked with:

```bash
apksigner verify --print-certs app/build/outputs/apk/debug/app-debug.apk
```

Release builds use the separate key from `keystore.properties` at the repo
root. That file, `*.jks`, and `*.keystore` are gitignored. The only exception is
`keystore/debug.keystore`, which is deliberately public.
