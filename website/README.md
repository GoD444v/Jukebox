# Jukebox — website

The promotional site for **Jukebox**, a free, open-source YouTube Music client for Android.
Built as a static site: plain HTML, CSS, and JavaScript. No framework, no build step, no
dependencies to install. The design ports the app's cream-and-ink neo-brutalist palette,
chunky borders, and hard offset shadows.

![Jukebox social preview](assets/brand/og-image.jpg)

## Quick start

Any static file server works. From this folder:

```bash
python3 -m http.server 8080
```

Then open <http://localhost:8080>. Do not open `index.html` as a `file://` URL — the
GitHub API fetch and the `<dialog>` element behave better over HTTP.

There is no `npm install`, no compile step, and no generated output. Edit a file, reload.

## What is in the box

```
website/
├── index.html               Landing page: hero, screens, features, together, GitHub, download, FAQ
├── security.html            Trust center: checksums, signing cert, permissions, data flows
├── press.html               Press and brand kit: facts, boilerplate, assets, usage rules
├── privacy.html             Privacy policy (website + app)
├── terms.html               Terms of use
├── 404.html                 Self-contained skipped-track page
├── DISTRIBUTION.md          Launch checklist, channel list, and ready-to-post copy
├── site.webmanifest         PWA metadata
├── robots.txt               Crawler rules (replace the sitemap domain)
├── sitemap.xml              Sitemap (replace the placeholder domain)
├── ads.txt.example          Template for ad network verification
├── .nojekyll                Keeps GitHub Pages from running Jekyll
├── .well-known/
│   └── security.txt         Security contact and disclosure policy
├── css/
│   ├── styles.css           Base system: tokens, type, layout, components, responsive rules
│   └── crafted.css          Editorial layer: paper sky, pixel jukebox, listening scene
├── js/
│   ├── config.js            Site + release + ad configuration (edit this first)
│   ├── ads.js               Ad renderer: house / AdSense / custom, with consent gate
│   ├── main.js              Nav, listening scene, carousel, FAQ, download timer, share, consent, GitHub API
│   └── trust.js             Copy buttons + local APK SHA-256 checker (no network)
└── assets/
    ├── brand/               Icons, favicon, OG image
    ├── fonts/               Self-hosted Space Grotesk variable font
    ├── press/               Downloadable press kit ZIP
    └── screenshots/         Optimised app screenshots
```

## Design and motion

`css/styles.css` holds the base system: tokens, type, layout, hero, cards, dialogs, and the
responsive rules. `css/crafted.css` is the editorial layer loaded after it: the blocky paper-sky
hero, the pixel jukebox, the pinned listening scene, the download horizon, and the scroll-linked
decoration.

The home page is built as one listening session:

1. **Hero** — cream paper sky, stepped pixel terrain, block doodles, a CSS-built floor jukebox,
   and a "scroll to spin" cue.
2. **The listening scene** — above 900px, `main.js` adds `.is-enhanced` and the section becomes a
   330vh sticky scene. Scrolling sets `--p` (0 → 1) on the section; CSS uses it for parallax depth,
   record scale, phone tilt, pixel drift, and the RPM/route readout. The three steps and phone
   screens crossfade at one-third intervals.
3. **Screens → download** — the existing product sections continue unchanged, and the download
   block gets a blocky horizon behind the card.

The visual language is original: chunky borders, hard shadows, stepped SVG paths, and CSS-only
block art. No Minecraft textures, logos, or assets are used.

No WebGL, canvas, or animation library is involved. Each scroll frame writes a single custom
property; transforms stay on the compositor.

### Fallbacks

- **No JavaScript:** `.is-enhanced` is never added. The listening scene stays a normal section
  with all three steps visible, a full progress track, and no scroll cue.
- **Reduced motion:** `initFlightScene()` exits before enhancing, and `crafted.css` removes the
  transforms, animation, sticky pinning, and the hero cue.
- **Narrow screens (≤900px):** the scene is deliberately not pinned. It renders as a stacked
  editorial section so the copy and phone stay readable without a sticky viewport trap.
- **Content order:** the scene visual is `aria-hidden`; the steps are the source of truth for
  screen readers and appear in the same order with or without JavaScript.

The hash verification strip, press kit, security page, ad slots (`top`, `inline`, `modal`), and
download dialog are independent of the listening scene. Editing the decoration should not require
touching them.

## Before you deploy

Work through this list once before publishing.

1. **Confirm the canonical host.** The site currently canonicalizes to
   `https://god444v.github.io/Jukebox/`. That base is repeated in each page's
   `canonical` and `og:url`, in `sitemap.xml`, and in `robots.txt`. If a custom
   domain replaces GitHub Pages, update all of them together, plus the
   `<base href="/Jukebox/">` in `404.html` (a domain root uses `/`).
2. **Keep social previews absolute.** Each page points `og:image` and
   `twitter:image` at
   `https://god444v.github.io/Jukebox/assets/brand/og-image.jpg`. Crawlers do not
   resolve relative image paths reliably, so keep the absolute form when the
   canonical host changes.
3. **Check `js/config.js`.** The defaults already point at `GoD444v/Jukebox`, `v2.0.0`, and
   `82 MB`. The page refreshes the version, APK size, stars, and forks from the public GitHub
   API at runtime, so stale fallbacks only matter if the API is blocked. Until the
   `GoD444v/Jukebox` repository is public, those API calls return 404; the page silently keeps
   the bundled values and the browser console logs the failed requests. That is expected.
   Also check `website_url` in `app/src/main/res/values/strings.xml`: it currently points at
   `https://god444v.github.io/Jukebox/?download=1`. Change that one string when a custom domain
   is live. The `?download=1` flag skips the intro and opens the 30-second gate immediately.
4. **Update the trust page for every release.** `security.html` hardcodes the verified release,
   file size, SHA-256, and certificate fingerprint. Update those values and the release list
   before publishing a new APK. The homepage strip refreshes its hash from the GitHub API, but
   the trust page is deliberately static so it cannot silently verify the wrong file. v2.0.0 is
   debug-signed; when the next build gets a real release key, update the signing status and the
   upgrade note at the same time. See [Trust and verification data](#trust-and-verification-data).
5. **Rebuild the press kit** if icons, screenshots, or the release facts change. The ZIP lives
   at `assets/press/jukebox-press-kit.zip`; regenerate it with the files listed in
   [Press kit](#press-kit).
6. **Configure ads — or don't.** The default `provider: "house"` makes zero third-party
   requests and shows a GitHub support card in each slot. Read [ADS-SETUP.md](ADS-SETUP.md)
   before enabling a network.
7. **Add a donate link if you have one.** Set `donate` in `js/config.js`; the hidden Donate
   button appears automatically. Leave it empty to keep it hidden.
8. **Create `ads.txt`** from `ads.txt.example` only if your network requires it. Do not ship
   placeholder publisher IDs.
9. **Review the legal pages.** They describe the site and app as built, but they are templates,
   not legal advice. Update the contact method and have someone qualified review them if you
   operate commercially.
10. **Update `.well-known/security.txt`.** Keep the contact URLs and the `Expires` date current;
    an expired file is worse than none. It is served as plain text from the site root.
11. **Verify there are no leftovers:**

   ```bash
   grep -rn "your-domain.example" . --exclude-dir=.git
   ```

## Deploying

The `website/` folder is the publish root. Deploy its **contents**, not its parent.

### GitHub Pages

1. Push this folder to the repository (for example, keep it at `website/`).
2. In **Settings → Pages**, choose **Deploy from a branch**, pick the branch, and set the
   folder to `/website` (or move the files to `/docs` and select that).
3. Wait for the build. GitHub serves `404.html` automatically for missing paths.
4. If the site lives at `https://user.github.io/repo/` (a project site, not a custom domain),
   open `404.html` and change `<base href="/">` to `<base href="/repo/">`. Other pages use
   relative links and need no change.

For a custom domain, add a `CNAME` file with the domain.

### Cloudflare Pages, Netlify, Vercel

- **Build command:** none
- **Output directory:** `website`
- **Framework preset:** none / static

All three serve `404.html` for missing routes by default. Enable HTTPS and HTTP/2 or HTTP/3.

### Any other host

Upload the contents of `website/` to the web root. Ensure:

- `index.html` is the directory index.
- `.woff2` is served as `font/woff2` (most servers do this).
- Missing routes return `404.html` with a 404 status.
- The host does not inject analytics or ads of its own.

## Configuration

`js/config.js` is the single place for site-level settings.

| Key | What it does |
| --- | --- |
| `app` | Fallback name, version, size, minimum Android, licence. Rendered before the API responds. |
| `github.repo` | `owner/name` used for the API calls. |
| `github.latestDownload` | Fallback download URL used before the API resolves the newest APK. |
| `donate` | Optional donation URL. Empty string hides the button. |
| `share` | Title and text used by the Web Share API. |
| `ads.provider` | `"house"`, `"adsense"`, or `"custom"`. |
| `ads.consentKey` | localStorage key for the ad consent choice. |
| `ads.house` | Copy and CTA for the self-hosted fallback ad. |
| `ads.adsense` | AdSense client and per-slot IDs. |
| `ads.custom` | Per-slot HTML or iframe source for any other network. |

### Download flow

Every `[data-download]` link opens a modal with a 30-second timer. When the timer ends, the
download button appears and the browser navigates to the APK after about a second. The modal
deliberately has no skip link: the primary button always goes through the timer, matching the
Echo-style funnel. If JavaScript fails, every button is a normal link to GitHub Releases.

On load, `main.js` requests:

- `https://api.github.com/repos/GoD444v/Jukebox`
- `https://api.github.com/repos/GoD444v/Jukebox/releases/latest`

When the URL carries `?tag=<tag>` (the app's pin), it requests
`/releases/tags/<tag>` instead, under a separate cache key. It updates the version labels,
APK size, star/fork counts, and every download URL. Responses
are cached in `localStorage` for one hour to stay well inside GitHub's unauthenticated rate
limit. Failures are silent: the static values stay in place. If the latest release has no APK
asset, the download URL stays on the releases page.

You can edit the fallback values in two places: the HTML (for no-JS visitors) and
`js/config.js` (for the scripts). Keep them roughly in sync.

### App update funnel

The Android app and this site share one source of truth: **GitHub Releases**.

1. On launch (and from Settings), the app asks the GitHub Releases API for the newest
   builds. Stable checks skip pre-releases; the **Beta updates** switch includes them.
2. It compares the release tag with the installed `versionName`.
3. If the release is newer, it shows the release notes. Notes come from a `changelog.json`
   release asset, then the conventional release-download URL, then the release body parsed
   as Markdown. `release/changelog.json` in this repository is the template.
4. The app posts an update notification if the user left notifications enabled, then opens
   the update window.
5. **Update** opens `website_url` with `?download=1` and, when the version is known,
   `&tag=<release-tag>`. The site skips its intro and opens the 30-second gate. When the timer
   ends, the browser follows that tag's APK (or `releases/latest` when no tag is given),
   resolved from the GitHub API.
6. After an app update, the app fetches the notes for the newly installed version and shows
   them once as **What's New**.

The website never updates an installed app, and the app never installs an APK silently.
Publishing a GitHub Release is the only action that changes the version both surfaces see.
The trust page, press kit, and bundled fallbacks are deliberately static and still need the
manual release edits described above.

### Trust and verification data

`security.html` is the public trust center. It is static on purpose: a checksum that changes
itself from an API is useful for convenience, but the page a cautious user reads before
installing should be reviewable and stable. Update it whenever you publish a release.

**Get the APK hash.** The GitHub Releases API includes a `digest` field for each asset:

```bash
curl -fsSL https://api.github.com/repos/GoD444v/Jukebox/releases/latest \
  | python3 -c "import sys,json; r=json.load(sys.stdin); [print(a['name'], a.get('digest')) for a in r['assets']]"
```

Or hash the downloaded file directly:

```bash
sha256sum Nebula-v2.0.0.apk
```

**Get the signing certificate fingerprint.** With Android SDK build-tools:

```bash
apksigner verify --print-certs Nebula-v2.0.0.apk
```

Use the **Signer #1 certificate SHA-256 digest** value. The current release uses
`87:0E:33:C0:DF:3B:AD:D6:35:8B:FA:B4:9C:12:66:7A:91:76:29:81:8F:DD:4B:3D:2D:5E:1B:D1:1C:69:0D:F0`,
which is the same certificate used by v1.0.0. If that ever changes, Android will reject an
update over the previous version; investigate before publishing.

**Keep the claims honest.** The page says there is no reproducible-build attestation and no
third-party audit. Do not remove those limits unless they become false. The checksum proves
the file matches what was published; the signature proves continuity; neither proves the
binary was built from the source.

**Update the numbers.** When the release changes, update:

- the title, hero meta, and release heading in `security.html`;
- the file name, byte size, SHA-256, certificate fingerprint, and source tag;
- the release list at `#signing`;
- the `data-expected` and `data-release` attributes on the browser hash checker;
- the matching fallback hash in `index.html` (`[data-release-sha]`);
- the facts and boilerplate in `press.html` if the version or size changed.

### Press kit

`press.html` is the public press page. The downloadable ZIP is built from existing assets, so
there is no separate source to maintain. Rebuild it after changing icons, screenshots, or
release facts:

```bash
python3 - <<'PY'
from zipfile import ZipFile, ZIP_DEFLATED
from pathlib import Path

root = Path('.')
out = root / 'assets/press/jukebox-press-kit.zip'
with ZipFile(out, 'w', ZIP_DEFLATED) as z:
    z.write('assets/brand/icon-512.png', 'brand/icon-512.png')
    z.write('assets/brand/icon-192.png', 'brand/icon-192.png')
    z.write('assets/brand/icon-180.png', 'brand/icon-180.png')
    z.write('assets/brand/og-image.jpg', 'brand/og-image.jpg')
    for p in sorted((root / 'assets/screenshots').glob('*.jpg')):
        z.write(p, f'screenshots/{p.name}')
print(out, out.stat().st_size, 'bytes')
PY
```

The ZIP should also contain a `README.txt` with the current facts, boilerplate, usage rules,
and contact link. The existing archive includes one; update it when the facts change.

### Distribution

See [DISTRIBUTION.md](DISTRIBUTION.md) for the pre-launch checklist, directory submissions,
launch copy, UTM conventions, and the weekly distribution routine. The short version: fix the
funnel before driving traffic, submit to directories that match the project's actual
eligibility, and never buy reviews or astroturf.

### Editing content

- **Colours and spacing:** the `:root` block at the top of `css/styles.css`.
- **Copy and sections:** `index.html`, roughly in page order.
- **FAQ:** each item is a native `<details>` element. The JavaScript closes the others when
  one opens; the markup still works with JavaScript disabled.
- **Screenshots:** replace the files in `assets/screenshots/` and keep the `width` and
  `height` attributes accurate to avoid layout shift. Use portrait JPEGs around 540 px wide.
- **Icons:** the SVG sprite at the top of `index.html`. Icons are stroke-based and inherit
  `currentColor`; filled icons use `class="icon icon--fill"`.

### Accessibility and performance notes

- Colour contrast targets WCAG AA for body text; focus styles are always visible.
- Touch targets are at least 44 × 44 px on interactive elements.
- All animation is disabled under `prefers-reduced-motion: reduce`.
- The font is self-hosted and preloaded; there is no third-party font request.
- Images have explicit dimensions. Below-the-fold screenshots are lazy-loaded.
- The site is fully usable without JavaScript: navigation, FAQ, download links, legal pages,
  trust data, and the press kit are plain HTML. The countdown, live GitHub figures, copy
  buttons, and browser hash checker are enhancements.
- The APK hash checker uses `crypto.subtle` locally. It never uploads the selected file and
  is only revealed when Web Crypto is available.
- The only third-party requests are the GitHub API (after load), the VirusTotal link you
  choose to open, and any ad network you explicitly enable and the visitor consents to.

## Ads

The site has three labelled slots: `top` (under the hero), `inline` (after features), and
`modal` (inside the download dialog). All three default to a self-hosted house ad. Third-party
ads are blocked until the visitor clicks **Accept ads**. See [ADS-SETUP.md](ADS-SETUP.md) for
provider-by-provider instructions, consent requirements, and policy warnings.

## Legal and content notes

- Jukebox is an independent third-party client. The site states clearly that it is **not
  affiliated with YouTube or Google** and that it **does not host or distribute audio**.
  Keep those statements if you edit the copy.
- The app is **GPL-3.0**. The site links to the licence and the source.
- The app has **no ads**. The site says so in the hero, FAQ, download section, consent
  banner, and footer. Do not enable a network that injects ads into the app or misrepresent
  this claim.
- `privacy.html` and `terms.html` are practical templates, not legal advice. If you add a new
  ad network, analytics tool, or data collection, update the privacy policy before deploying.
- The 404 page is intentionally self-contained so it works at any URL depth. If you change
  the brand palette, update its inline styles too.

## Credits

- App and screenshots: [GoD444v/Jukebox](https://github.com/GoD444v/Jukebox), GPL-3.0.
- Typeface: [Space Grotesk](https://github.com/floriankarsten/space-grotesk) by Florian
  Karsten, SIL Open Font License 1.1.
- Icons: custom SVG strokes drawn for this site.
- Site: hand-written HTML, CSS, and JavaScript for the Jukebox project.

## Final check

```bash
python3 -m http.server 8080
```

- [x] Hero, marquee, carousel, features, together card, GitHub card, download, FAQ, support
- [x] Every download button opens the modal; timer reaches zero; APK link resolves
- [x] Direct GitHub links open in a new tab
- [x] Mobile nav opens, closes on link tap, and traps nothing
- [x] Carousel arrows, drag, and keyboard arrows work
- [x] FAQ opens one item at a time
- [x] Share button uses the native sheet or copies the URL
- [x] Ad slots show the house card; consent banner stays hidden with `provider: "house"`
- [x] After enabling a network, the banner appears, and declining keeps house ads
- [x] 320–1440 px layouts have no horizontal scroll
- [x] `security.html` shows the current release hash, certificate, and permissions
- [x] The browser hash checker matches the released APK and rejects a modified file
- [x] `press.html` downloads the ZIP, icons, social card, and screenshots
- [x] Copy buttons are hidden without JavaScript and work with it
- [x] `privacy.html`, `terms.html`, and `404.html` render and link back correctly
