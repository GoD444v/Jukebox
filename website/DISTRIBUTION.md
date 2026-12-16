# Jukebox — distribution kit

This is the working checklist for getting Jukebox in front of people without spamming them.
It covers the pre-launch fixes, the channels worth trying, copy you can paste, and the numbers
to watch. It is deliberately blunt about what will not work.

The public-facing versions live in [press.html](press.html) and [security.html](security.html).
This file is for the maintainer.

---

## 1. Ground rules

- **Do not buy reviews, upvotes, stars, or engagement.** It is easy to detect, it poisons the
  project's reputation, and it can get accounts and communities banned.
- **Do not call Jukebox “YouTube Premium free” or “a piracy app.”** It is an independent client
  that does not host or distribute audio. Say that plainly.
- **Do not spam the same post into ten subreddits on the same day.** Read each community's
  self-promotion rules first. Ask the mods when the rules are unclear.
- **Do not promise features that are not in the release.** “Upcoming” is not “available.”
- **Do not hide the legal gray area.** Jukebox is a third-party client for a service with its
  own terms. Users should understand that before installing.
- **Fix the funnel before driving traffic.** A launch that sends 10,000 people to a broken
  download is worse than no launch.

---

## 2. Before driving any traffic

Work through this once. It is the difference between a launch and a shrug.

### Site

- [x] Canonical host is set to `https://god444v.github.io/Jukebox/` in `sitemap.xml`,
      `robots.txt`, and every page's `canonical` / `og:url`.
- [x] `og:image` and `twitter:image` are absolute URLs.
- [x] Canonical links are present on every indexable page; the 404 page is `noindex`.
- [ ] Add the site to Google Search Console and Bing Webmaster Tools; submit the sitemap.
- [ ] Add privacy-friendly analytics (Plausible, Umami, GoatCounter, or server logs). If you
      use cookies or a third-party tool, update `privacy.html` and the consent banner first.
- [ ] Verify the site at 320, 390, 768, and 1440 px.
- [ ] Run an accessibility check on the homepage, trust page, and press page.
- [ ] Confirm every page has a working title, description, and social image.
- [ ] Confirm the 404 page works at the deployed path.

### Release

- [ ] Tag the release and write release notes that say what changed, what broke, and how to
      upgrade. “Bug fixes” is not release notes.
- [ ] Name the APK predictably. The existing v2.0.0 asset is `Nebula-v2.0.0.apk` because it predates the rename; future builds should use `Jukebox-vX.Y.Z.apk`.
- [ ] Publish the SHA-256 in the release notes and on `security.html`.
- [ ] Verify the signing certificate matches the previous release.
- [ ] Update `press.html` and `assets/press/jukebox-press-kit.zip` with the new version, size,
      and facts.
- [ ] Test the download from a logged-out browser and from a phone.
- [ ] Check the APK installs over the previous version without uninstalling.

### Funnel events

Add these before launch so you can tell what worked:

- `download_click` — every `[data-download]` click.
- `download_complete` — the timer completed and the GitHub asset URL opened.
- `github_click` — stars, releases, issues.
- `security_view` — trust page visits.
- `press_kit_download` — ZIP downloads.
- `faq_open` — which questions people actually open.
- `carousel_use` — screenshots viewed, if you want a content signal.

Keep the event names stable. A spreadsheet of pageviews without conversion data will not tell
you whether the launch worked.

---

## 3. Positioning

**One line:** Jukebox is a free, open-source, ad-free YouTube Music client for Android with
word-timed lyrics, offline downloads, and a neo-brutalist interface.

**Who it is for:** Android users who want a local-first music player, a distinctive interface,
and no ads or account requirement; open-source and customization enthusiasts; people who
already use YouTube Music and want a different client.

**What makes it different:**

- word-timed lyrics with multiple providers;
- offline downloads and local-library playback in one player;
- a real equalizer, Listen Together, and six themes;
- GPL-3.0 source, no ads, no analytics, no account required;
- a genuinely unusual visual identity, not another Material clone.

**What not to claim:**

- “Unlimited free music” — playback depends on YouTube Music and your region.
- “YouTube Premium for free” — wrong, and it invites the wrong audience.
- “No ads, ever, anywhere” — the app has no ads; the website has labelled ad slots.
- “Officially supported” — it is independent.
- “Works in every country” — availability follows YouTube Music.

**Disclosure line to keep:** “Jukebox is an independent third-party client. It is not affiliated
with, endorsed by, or sponsored by YouTube or Google. It does not host or distribute audio.”

---

## 4. Channels

### Tier 1 — do these first

| Channel | What to do | Notes |
| --- | --- | --- |
| GitHub Releases | Source of truth for every build. | Pin the release; include checksum and install notes. |
| GitHub repo | Make the README do the selling. Add screenshots, features, install, verify, license, disclaimer. | The repo is the second-most-visited page after the site. |
| AlternativeTo | Create or claim the listing; link to the official site and repo. | Free, high-intent traffic. |
| IzzyOnDroid | Submit the APK/repo for inclusion. | FOSS-friendly; read the inclusion rules and signing requirements first. |
| Awesome lists | PR to relevant “awesome Android”, “awesome FOSS”, and “awesome Kotlin” lists. | Follow each list's contribution rules; one relevant PR, not five. |

### Tier 2 — community launches

| Channel | What to do | Notes |
| --- | --- | --- |
| Hacker News | Show HN with a technical angle, not marketing copy. | Post when you can answer comments for a few hours. |
| Reddit | r/androidapps, r/fossdroid, r/opensource, r/Android (strict rules). | Read the sidebar; ask mods; participate before posting. |
| Product Hunt | Launch with a clear tagline, gallery, and first comment. | Best with a demo video and a real call to action. |
| Lemmy / Mastodon / Bluesky | Short post with a screenshot and a link. | FOSS audiences are active here; no hashtag soup. |
| X / Threads | 3–5 post thread: problem, demo, features, link. | Do not tag unrelated accounts. |

### Tier 3 — earned media

| Channel | What to do | Notes |
| --- | --- | --- |
| Android blogs | Send a short tip to Android Police, XDA, Android Authority, It's FOSS, FOSS Post. | Lead with the open-source/no-ads angle and a demo link. |
| YouTube reviewers | Offer a review build and a fact sheet. | Small channels often convert better than big ones. |
| Newsletters | Pitch FOSS/Android newsletters with one paragraph and a link. | No attachments; link to the press page. |
| Podcasts | Offer a 15-minute segment on building a client in Compose. | The technical story is more bookable than the product. |

### Do not bother yet

- Paid app-review sites with “guaranteed installs”.
- Mass DMs to influencers.
- Subreddits that explicitly ban self-promotion.
- F-Droid until you have read the inclusion policy and the legal risk. A third-party YouTube
  client may be rejected; do not treat submission as a launch plan.
- “Top 10 apps” listicles that charge for placement.

---

## 5. Copy you can paste

### Show HN

**Title:** Show HN: Jukebox – an open-source, ad-free YouTube Music client for Android

**Body:**

> I built Jukebox because I wanted a music player that felt like a physical object, not another
> Material clone. It is a third-party YouTube Music client written in Kotlin and Jetpack
> Compose: word-timed lyrics, offline downloads, a studio equalizer, local playlists, Listen
> Together, and six themes.
>
> The app has no ads, no analytics, and no account requirement. The source is GPL-3.0, and the
> release page publishes a SHA-256 checksum and signing certificate so you can verify the APK
> before installing.
>
> It is early software and the rough edges are visible. I would especially value feedback on
> the playback queue, lyrics timing, and the install flow.
>
> Site: https://god444v.github.io/Jukebox/
> Source: https://github.com/GoD444v/Jukebox

### Reddit

**Title:** Jukebox – a free, open-source, ad-free YouTube Music client for Android

**Body:**

> I have been building Jukebox, an independent YouTube Music client for Android. It is written
> in Kotlin and Jetpack Compose, licensed GPL-3.0, and has no ads, analytics, or account
> requirement in the app.
>
> What is in it: word-timed lyrics, offline downloads, local-library playback, a studio
> equalizer, Listen Together, six themes, and a design that does not look like everything else.
>
> It is early development, so expect bugs. The release page has the APK, checksum, and signing
> certificate if you want to verify it first. I am happy to answer questions about the build,
> the lyrics pipeline, or the Compose UI.
>
> Site: https://god444v.github.io/Jukebox/
> Source: https://github.com/GoD444v/Jukebox
>
> Jukebox is not affiliated with YouTube or Google and does not host or distribute audio.

### Product Hunt

**Tagline:** A free, open-source music client that refuses to be boring.

**Description:** Jukebox is an independent YouTube Music client for Android with word-timed
lyrics, offline downloads, a studio equalizer, local playlists, Listen Together, and six
themes. No ads, no analytics, no account required. GPL-3.0, with a published APK checksum and
signing certificate.

**First comment:** Explain why you built it, what is still rough, and what feedback you want.
Link to the security page, not just the download.

### Mastodon / Bluesky

> Jukebox v2.0.0 is out: a free, open-source, ad-free YouTube Music client for Android.
> Word-timed lyrics, offline downloads, a real equalizer, six themes, and a chunky interface
> that does not look like a default template. GPL-3.0. APK checksum and signing cert are
> published. https://god444v.github.io/Jukebox/

### Newsletter pitch

> Subject: Open-source Android music client with word-timed lyrics
>
> Hi — I maintain Jukebox, a GPL-3.0 YouTube Music client for Android built with Kotlin and
> Compose. It has no ads, analytics, or account requirement, and the release page publishes a
> verifiable APK checksum. If your readers follow FOSS Android apps, I would love to send a
> review build or answer questions. Press kit: https://god444v.github.io/Jukebox/press.html

### 30-second demo script

1. Open on the home screen. Say: “This is Jukebox, a free and open-source music client.”
2. Tap a song, then open lyrics. Say: “Word-by-word timing, not just line-by-line.”
3. Show the equalizer and theme switcher. Say: “Six palettes and a real EQ.”
4. Show a download in progress. Say: “Offline playback, no account.”
5. End on the security page. Say: “The APK checksum and signing certificate are published.”

---

## 6. UTM links and measurement

Use the website URL for campaigns, not the GitHub APK URL. GitHub does not give you referral
data, and you want the landing page to explain the app first.

```
https://god444v.github.io/Jukebox/?utm_source=reddit&utm_medium=social&utm_campaign=launch_v2
https://god444v.github.io/Jukebox/?utm_source=hn&utm_medium=social&utm_campaign=show_hn_v2
https://god444v.github.io/Jukebox/?utm_source=producthunt&utm_medium=launch&utm_campaign=launch_v2
https://god444v.github.io/Jukebox/?utm_source=newsletter&utm_medium=email&utm_campaign=outreach_v2
```

Keep the source names lowercase and stable. Do not put UTMs on internal links; they break
analytics attribution and make shared URLs ugly.

### Metrics that matter

- **Download clicks** from the site, by source.
- **GitHub release asset downloads** — `download_count` in the releases API. This counts
  downloads, not unique people.
- **Stars and forks** — a rough interest signal, not a business metric.
- **Trust page views** — people who care enough to verify.
- **Press kit downloads** — a proxy for coverage interest.
- **Returning visitors** — the only sign that the site is worth remembering.
- **Issues with reproductions** — the health of the user base.

### A simple weekly review

Every Monday, write down:

1. Visitors by source.
2. Download clicks and GitHub downloads.
3. Which page or post produced them.
4. One thing to fix in the funnel.
5. One channel to try next.

Do this for four weeks before deciding a channel “does not work”.

---

## 7. 30-day launch calendar

### Week 1 — foundation

- Fix the site, release notes, checksum, press kit, and legal pages.
- Add analytics and the funnel events.
- Write the README improvements and record the demo.
- Ask five honest people to install it and report where they got stuck.

### Week 2 — soft launch

- Post in one or two small communities where you are already a participant.
- Submit to AlternativeTo and one awesome list.
- Send five personalized newsletter/blog tips.
- Fix the top three install or playback problems.

### Week 3 — main launch

- Show HN on a Tuesday–Thursday morning (US time), then stay for comments.
- Post the demo clip on Mastodon/Bluesky/X.
- Submit to Product Hunt only when the site and APK are stable.
- Send a second, different angle to writers: the Compose UI, the lyrics pipeline, or the
  no-ads architecture. Do not resend the same pitch.

### Week 4 — follow-through

- Publish an honest changelog and a “what I learned” post.
- Thank the communities that helped; answer unanswered issues.
- Double down on the one channel that produced real installs.
- Remove or pause the channels that produced nothing. Do not keep posting out of guilt.

---

## 8. Outreach template

Keep it short, specific, and free of attachments.

> Hi [name],
>
> I maintain Jukebox, a free and open-source YouTube Music client for Android built with Kotlin
> and Jetpack Compose. It has word-timed lyrics, offline downloads, a real equalizer, and no
> ads or analytics in the app. The APK checksum and signing certificate are published.
>
> I am not asking for a review — I saw your piece on [specific article] and thought the
> local-first angle might fit. Press kit and screenshots: [link]. Happy to send a review build
> or answer technical questions.
>
> Thanks,
> [name]

If they do not reply, do not follow up more than once. A second email is persistence; a third
is spam.

---

## 9. Post-launch checklist

- [ ] Reply to every substantive comment for the first 48 hours.
- [ ] File the real bugs in GitHub Issues; do not lose them in a thread.
- [ ] Ship a patch release for launch-blocking bugs within a week.
- [ ] Write down which channel produced downloads, not just traffic.
- [ ] Update the press page with any new facts.
- [ ] Thank the people who helped; credit contributors in the release notes.
- [ ] Take a day off. Launch week is a sprint, not a sustainable pace.
