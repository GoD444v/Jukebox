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

## Release signing key (private — never commit it)

> [!WARNING]
> The private release keystore and its passwords must **never** be committed
> to this repository or embedded in the app. Anyone with them can sign
> malicious updates as you. Keep offline, encrypted backups instead.

A release key was generated on the maintainer PC on 2026-12-26 because no
private release key was present on that machine. Only its **public**
fingerprint is recorded here:

- Keystore file (local only, gitignored): `jukebox-release.jks` at repo root
- Credentials file (local only, gitignored): `keystore.properties` at repo root
- Key alias: `jukebox-release`
- Certificate owner: `CN=GoD444v, O=Jukebox, C=IN`
- Key algorithm: RSA 4096-bit, SHA384withRSA, validity 10,000 days
- Certificate SHA-256:
  `5D:30:5C:AD:D4:D6:22:D0:06:36:B4:2F:39:85:4F:26:D6:21:CE:1D:90:EF:28:E3:7C:C0:80:05:42:9`
- Certificate SHA-256 (unformatted, as printed by `apksigner`):
  `5d305cadd4d622d00636b42f39854f26d621ce1d90ef28e37cc217cc08005429`
- Certificate SHA-1:
  `18:30:FF:82:F4:B7:32:DA:6D:4B:E8:4C:FD:F8:F3:1F:0A:C6`

This is a **new signer identity**: APKs signed with it do not update in place
over installs signed with any earlier release/debug key. Back up
`jukebox-release.jks` together with `keystore.properties` (which holds the
passwords) in at least two secure, offline locations. Losing them repeats
the v2.0.0 lost-key problem: no future build could ever update over installs
signed with this key.
