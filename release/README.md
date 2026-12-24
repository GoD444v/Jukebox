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
Yes, the debug key is in the repo — deliberately: it is backed up here so
it can never be lost the way the v2.0.0 debug key was (we're sorry about
that; see the apology below). Never use that key for a release. The release
keystore and `keystore.properties` stay outside the repository and must be
backed up before uploading a build.

## v2.0.0 facts

- APK: `Nebula-v2.0.0.apk`
- versionCode: `2`
- size: 86,027,148 bytes (about 82 MB)
- SHA-256: `2a5a2a98a1fb0ad40710b41d10f31657047767b5dfe0f810a356240a2d6a4d06`
- signing certificate SHA-256:
  `87:0E:33:C0:DF:3B:AD:D6:35:8B:FA:B4:9C:12:66:7A:91:76:29:81:8F:DD:4B:3D:2D:5E:1B:D1:1C:69:0D:F0`
- The v2.0.0 APK is debug-signed and still uses the `nebula.music` application
  ID. It remains the published legacy build until a signed 2.5.0 APK ships.
  Future artifacts should be named `Jukebox-vX.Y.Z.apk`.

## Signing — an apology for v2.0.0

We're sorry: v2.0.0 was signed with the standard Android debug key, and we
failed to back that key up. It is lost, so it can never sign an update for
the v2.0.0 install. The debug key is backed up now: `keystore/debug.keystore`
is committed in this repository (checksum and fingerprints in
[`keystore/README.md`](../keystore/README.md)), and the `debug` build type
in `app/build.gradle.kts` signs with it — yes, the debug key is in the repo.
It is the well-known public debug key, for debug builds only. Release
builds continue to sign with the separate private release key, which stays
outside the repository and must be backed up before publishing.

## 2.5.0 in preparation (not yet published)

- Application ID and namespace: `jukebox.music`
- versionCode: `4`; versionName: `2.5.0`
- Suggested APK name: `Jukebox-v2.5.0.apk`
- `release/changelog.json` in this folder is the payload for 2.5.0.
- APK size, SHA-256, and signing certificate fingerprint: **to be filled in
  at publish time**, once the signed release APK is built. Do not copy the
  v2.0.0 or 2.1.0-candidate numbers forward.

`jukebox.music` is a new app identity. Android installs it alongside a
`nebula.music` build instead of updating it in place, and app data is not
migrated automatically. Use Jukebox's backup and restore flow to move playlists
and settings. Publish 2.5.0 with the backed-up release key; the lost v2.0.0
debug key cannot sign an update for it.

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
