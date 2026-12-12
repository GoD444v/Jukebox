# Ad setup

The Jukebox site has three ad slots and three possible providers. **The default is a
self-hosted house ad** — no third-party scripts, no cookies, no network requests. This guide
covers how to change that safely, and what to avoid.

Files involved:

- `js/config.js` — provider choice, IDs, house copy.
- `js/ads.js` — renders slots, loads AdSense, injects custom tags, handles consent.
- `privacy.html` — must be updated when you enable a network.
- `ads.txt.example` — template for seller verification.

## How slots work

| Slot | Location | Default size |
| --- | --- | --- |
| `top` | Between the hero and the marquee | 118 px min-height |
| `inline` | Between features and Listen Together | 286 px min-height |
| `modal` | Inside the download dialog, under the meta chips | 270 px min-height |

Each slot is marked with an “Advertisement” label. On page load, `ads.js` picks a provider per
slot:

1. If the provider is `house`, or the visitor has not accepted ads, it renders the house card.
2. If AdSense is configured and consented, it loads the AdSense library and inserts the slot.
3. If a custom tag exists for that slot and is consented, it injects the tag.

The consent banner **only appears when a network is configured**. House ads need no consent.

### Consent behaviour

- Choice is stored in `localStorage` under `jukebox-ads-consent` (`granted` or `denied`).
- Nothing third-party loads before `granted`.
- “Essential only” keeps house ads and dismisses the banner.
- To change the choice: clear site data for the domain, or run
  `localStorage.removeItem("jukebox-ads-consent")` in the console and reload. A visible
  “Cookie settings” link is not included by default; add one if your jurisdiction requires
  persistent withdrawal access.
- The banner is a basic consent gate, **not a certified GDPR consent management platform**.
  See the AdSense section.

## Option 1 — House ads or a direct sponsor (recommended at launch)

This is the default and the safest option. It costs nothing and looks intentional.

Edit the `house` block in `js/config.js`:

```js
house: {
  title: "The app is free. The ads keep it that way.",
  text: "This space is ready for a sponsor. Until then, a star on GitHub helps keep the lights on.",
  cta: "Star the repo",
  url: "" // leave empty for the GitHub repo, or set a sponsor URL
}
```

To sell a slot directly, point `url` and `cta` at the sponsor, and replace `text` with their
one-line pitch. Keep the “Advertisement” label visible.

All three slots share the same house copy. If you want different copy per slot, edit
`renderSlot()` in `js/ads.js` to read `house.copy` keyed by slot name, or hard-code a variant
for `modal`.

## Option 2 — Google AdSense

### Before you apply

AdSense approval is not automatic, and this niche carries risk. The site promotes a
third-party YouTube Music client, which a reviewer may associate with copyrighted content or
“unusual” downloads. Make sure the site has:

- the real privacy policy and terms pages (already included),
- working navigation and original copy,
- a real domain with HTTPS, not a `file://` page or a raw IP,
- no pop-ups, auto-redirects, or deceptive download buttons,
- enough content to be more than a thin affiliate page.

If AdSense rejects the site, do not buy “approval” services. Consider a direct sponsor,
[EthicalAds](https://www.ethicalads.io/), [Carbon Ads](https://www.carbonads.net/), or
[BuySellAds](https://www.buysellads.com/) instead.

### Configuration

1. In `js/config.js`, set:

   ```js
   provider: "adsense",
   adsense: {
     client: "ca-pub-1234567890123456",
     slots: {
       top: "1234567890",
       inline: "0987654321",
       modal: "" // empty → this slot keeps the house ad
     }
   }
   ```

   Use your real publisher ID and the ad-unit IDs from AdSense. The client must start with
   `ca-pub-` followed by at least 8 digits or the loader refuses to run.

2. Create `ads.txt` from `ads.txt.example` at the **domain root**:

   ```text
   google.com, pub-1234567890123456, DIRECT, f08c47fec0942fa0
   ```

   Use the publisher ID without the `ca-` prefix. AdSense looks for
   `https://<your-domain>/ads.txt`, never a subfolder. A GitHub Pages
   **project** site (`https://god444v.github.io/Jukebox/`) cannot serve the
   root of `god444v.github.io`; use a custom domain (or another host where you
   control the domain root) before relying on AdSense. For a local check, load
   `http://127.0.0.1:8099/ads.txt`.

3. Deploy and open the site. Accept the consent banner. The AdSense script loads from
   `pagead2.googlesyndication.com`; the `<ins>` element is inserted into the slot.

### EEA, UK, and Switzerland

Google requires a **Google-certified CMP** for ads served to these regions, integrated with
the IAB TCF framework (or Google’s consent mode). The lightweight banner in this project is
not certified. Before serving AdSense to European traffic you should either:

- integrate a certified CMP (for example Google’s own consent management through AdSense /
  Funding Choices) and connect it to the site, or
- keep `provider: "house"` for those visitors, which requires geo-targeting outside this
  static site.

Do not describe the built-in banner as GDPR-compliant. It is a good-faith gate, not a
compliance product. Get local advice if you operate commercially in the EEA/UK.

### AdSense policy notes

- Never make an ad look like a download button or sit so close to one that a click is
  ambiguous. This site labels slots and uses a distinct house CTA, but keep checking.
- The `modal` slot is inside a timed download flow. Ads in modals can be considered
  disruptive. Safer: leave `adsense.slots.modal` empty so that slot stays a house ad.
- Do not ask visitors to click ads, and do not reward clicks.
- Do not run ads on the 404 or legal pages. They have no slots; keep it that way.
- Ads must not push content down after load. The slots reserve height, but AdSense can still
  expand. Check layout shift on mobile.
- Keep `ads.txt` accurate. Remove lines for networks you no longer use.

AdSense will not fill on `localhost` or on an unapproved domain. A blank slot there is not
necessarily a bug.

## Option 3 — Another network (Adsterra, Monetag, PropellerAds, direct tags)

Use the `custom` provider for any network that gives you a banner tag. If your provider
requires a site-wide script or meta verification, put that in the `<head>` of `index.html`
only after you trust the provider — it runs on every page.

### Recommended: iframe mode

Many ad tags use `document.write`, which breaks when injected after page load. Wrapping the
tag in an iframe isolates it and keeps it working:

```js
provider: "custom",
custom: {
  top: {
    mode: "iframe",
    height: 118,
    html: `
      <script type="text/javascript">
        atOptions = { key: "YOUR_KEY", format: "iframe", height: 90, width: 728 };
      </script>
      <script src="https://your-network.example/invoke.js"></script>
    `
  },
  inline: {
    mode: "iframe",
    height: 286,
    html: `<a href="https://sponsor.example/" target="_blank" rel="noopener">
             <img src="https://sponsor.example/banner.jpg" alt="Sponsor" style="width:100%">
           </a>`
  },
  modal: { mode: "iframe", height: 270, html: "" }
}
```

The iframe auto-measures its content after load when same-origin. For cross-origin tags, the
configured `height` is the fallback — set it to the real banner height to avoid layout shift.

### HTML mode

```js
custom: {
  inline: {
    mode: "html",
    html: `<div id="container-abc123"></div>
           <script async src="https://your-network.example/tag.js"></script>`
  }
}
```

`mode: "html"` executes the scripts **in the page**, with access to the page. Only paste code
you would run yourself. Prefer `iframe` for anything you did not write. Note that ad blockers
and browser tracking protection will block many of these networks; that is expected.

### Formats to avoid

- Pop-unders, pop-ups, and auto-redirects.
- Interstitials that cover the download button.
- “Direct link” ads that navigate the visitor away without a click.
- Adult or gambling creative on a music-app landing page.
- Any tag that modifies page content, injects extra buttons, or spoofs the download flow.

Networks that push these formats may pay more per impression, but they will burn the
audience and can get the domain flagged. A direct sponsor card usually outperforms low-quality
banner inventory on a site this size.

## Updating the privacy policy

When you enable a network, update `privacy.html` section 4 and section 6 with:

- the network’s name and a link to its privacy policy,
- what it collects (cookies, device identifiers, approximate location),
- whether ads are personalised,
- how to withdraw consent.

The current text describes the house-only default and the AdSense/custom case generically.
Replace “a custom ad tag supplied by another network” with the actual provider before launch.

## Testing

1. Serve the site over HTTP: `python3 -m http.server 8080`.
2. With `provider: "house"`, confirm no banner appears and the slots show the house card.
3. Set `provider: "adsense"` with a test client. Reload: the consent banner should appear.
4. Decline: slots stay house ads, no request to Google.
5. Clear the key, reload, accept: the AdSense script request appears in the Network panel.
6. Check the console for errors and the layout at 375, 768, and 1440 px.
7. Throttle to Slow 3G: the page content must render before ads load, with no major shift.
8. Run Lighthouse (Performance and Accessibility) and fix regressions.
9. Re-check on a real phone, with an ad blocker both on and off.

## Troubleshooting

| Symptom | Likely cause |
| --- | --- |
| House ad stays after setting `provider: "adsense"` | Client ID empty/invalid, slot ID empty, or consent not granted. |
| Banner never appears | Provider is `house`, no custom slot is configured, or a choice is already stored. |
| AdSense request loads but no ad | Domain not approved, ad blocker, new ad unit still learning, or no inventory for the region. |
| Custom tag blank | `document.write` tag used in `html` mode; switch to `iframe`. |
| Layout jumps when the ad loads | Iframe height too small or AdSense auto height; reserve the final size. |
| “Refused to load” in console | CSP, HTTPS mixed content, or the network blocks the domain. |

## Revenue reality check

Ad income scales with pageviews. A new landing page will earn very little from banner ads
until it has steady traffic; a single direct sponsor or a “sponsor this slot” arrangement is
often worth more than programmatic banners. The download timer exists to create a quality
impression, not to force clicks — keep it that way, and the site stays useful even with an
ad blocker installed.
