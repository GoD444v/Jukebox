# Jukebox release assets

This folder holds the release-note payload the updater reads. It is not bundled
into the APK.

## Update flow

```text
App start / Settings check
  -> GitHub Releases API (latest stable, or newest pre-release for beta)
  -> compare tag with installed versionName
  -> show release notes + update prompt
  -> "Update" opens the website (?download=1&tag=<tag>)
  -> 30-second ad gate
  -> GitHub Releases APK download for that tag
```

The app also passes the exact release tag it announced (`tag=vX.Y.Z` or
`tag=bX.Y.Z`), so the website resolves that release instead of whichever build
happens to be `releases/latest`. A beta prompt therefore never hands over the
stable APK.

The website never updates the app by itself, and the app never installs an APK
silently. Publishing a GitHub Release is the only event that changes the version
both surfaces see. The website reads version, size, SHA-256 and download links
from the GitHub API (cached for one hour); the app checks the same repository.

## Attach `changelog.json`

For every release, attach `changelog.json` to the GitHub Release as an asset.
The app looks for:

1. A release asset named `changelog.json`.
2. `https://github.com/GoD444v/Jukebox/releases/download/<tag>/changelog.json`.
3. The release body, parsed as Markdown.

Schema:

```json
{
  "description": "One short paragraph shown above the bullets.",
  "image": "https://example.com/optional-release-image.png",
  "changelog": [
    {
      "title": "Playback",
      "items": ["First change", "Second change"]
    }
  ]
}
```

`image` is optional and may be an empty string. `description` is optional when
the changelog has at least one section.

## Release checklist

1. Confirm `namespace`, `applicationId`, `versionCode`, and `versionName` in
   `app/build.gradle.kts`.
2. Update `release/changelog.json` for the release being published.
3. Build and sign the APK. Use a release key that is backed up before publishing.
4. Update the static facts that cannot come from the API:
   - `website/security.html` — SHA-256, size, certificate fingerprint.
   - `website/press.html` — version and release facts.
   - `website/index.html` — JSON-LD `softwareVersion` and `fileSize`.
   - `website/js/config.js` — fallback `app.version` and `app.size`.
   - `website/README.md` and this file, if the release process changes.
5. Create the GitHub Release:
   - Stable: leave **Set as a pre-release** unchecked.
   - Beta: check **Set as a pre-release** and prefix the tag with `b`
     (for example `b2.1.0`). Beta checks pick the newest non-draft release;
     stable checks skip every pre-release.
   - Attach the APK and `changelog.json`.
6. Deploy the site. The app and site both resolve the new release from GitHub.

## Debug signing key

Debug builds are signed with the committed, public debug key at
`keystore/debug.keystore`. Its alias, password, SHA-256, and certificate
fingerprints are documented in [`keystore/README.md`](../keystore/README.md).
Never use that key for a release. The release keystore and
`keystore.properties` stay outside the repository and must be backed up before
uploading a build.

## v2.0.0 facts

- APK: `Nebula-v2.0.0.apk`
- versionCode: `2`
- size: 86,027,148 bytes (about 82 MB)
- SHA-256: `2a5a2a98a1fb0ad40710b41d10f31657047767b5dfe0f810a356240a2d6a4d06`
- signing certificate SHA-256:
  `87:0E:33:C0:DF:3B:AD:D6:35:8B:FA:B4:9C:12:66:7A:91:76:29:81:8F:DD:4B:3D:2D:5E:1B:D1:1C:69:0D:F0`
- The v2.0.0 APK is debug-signed and still uses the `nebula.music` application
  ID. It remains the published legacy build until a signed 2.1.0 APK ships.
  Future artifacts should be named `Jukebox-vX.Y.Z.apk`.

## Built 2.1.0 candidate (not yet published)

- APK: `release/Jukebox-v2.1.0.apk` (gitignored; upload it with the release)
- versionCode: `3`; versionName: `2.1.0`
- size: 86,095,295 bytes (about 82 MB)
- SHA-256:
  `d18b713b6683d8dc7351875d63ced5a55670e0f22badbab0e44a90e894bbc001`
- signing certificate SHA-256:
  `CD:4C:4D:10:B6:93:E3:E8:C7:35:7D:08:0F:1D:17:17:4D:41:41:C8:F5:E7:D0:FA:6E:9C:51:9C:A6:B4:A5:5E`
- Verified with APK Signature Scheme v2 and v3. v1 is not used because
  `minSdk` is 24, which requires v2 support.
- Built on 2026-12-12 with AGP 9.2.1, Gradle 9.4.1, and a 4096-bit RSA release
  key. The key and `keystore.properties` are outside the repository and must be
  backed up before the upload.

The candidate has passed `assembleRelease`, the `LyricsStyleTest` and
`BackupManagerTest` unit tests, and `apksigner verify`. Publishing it is the
remaining step: create the GitHub Release, attach the APK and
`release/changelog.json`, and then update the static website facts listed in the
checklist above.

## Current source (2.1.0, built but not yet published)

- Application ID and namespace: `jukebox.music`
- versionCode: `3`; versionName: `2.1.0`
- Suggested APK name: `Jukebox-v2.1.0.apk`
- `release/changelog.json` in this folder is the payload for 2.1.0.

`jukebox.music` is a new app identity. Android installs it alongside a
`nebula.music` build instead of updating it in place, and app data is not
migrated automatically. Use Jukebox's backup and restore flow to move playlists
and settings. Publish the first 2.1.0 build with a release key that is backed
up; the v2.0.0 debug key cannot sign an update for it.

## Website URL

The app opens `website_url` from
`app/src/main/res/values/strings.xml`. It currently points at the GitHub Pages
address:

```text
https://god444v.github.io/Jukebox/?download=1
```

When a production domain is live, change that single string. The `?download=1`
flag makes the website skip its intro and open the 30-second download dialog
immediately. The app appends `&tag=<release-tag>` when it knows the exact
version, and the site resolves that tag's APK through the GitHub API. Without a
valid tag it falls back to `releases/latest`.
