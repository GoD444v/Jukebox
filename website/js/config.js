/* ==========================================================================
   JUKEBOX SITE CONFIG
   Edit this file to point the site at your release and ad accounts.
   Everything is optional except the GitHub details.
   ========================================================================== */

window.JUKEBOX_CONFIG = {
  app: {
    name: "Jukebox",
    version: "2.5.0",
    size: "82 MB",
    minAndroid: "7.0",
    license: "GPL-3.0"
  },

  github: {
    repo: "GoD444v/Jukebox",
    url: "https://github.com/GoD444v/Jukebox",
    releases: "https://github.com/GoD444v/Jukebox/releases",
    // Where the download buttons go before JavaScript resolves the newest APK.
    latestDownload: "https://github.com/GoD444v/Jukebox/releases/latest"
  },

  // Optional: add a Ko-fi, GitHub Sponsors, Liberapay, etc. URL.
  // The Donate button stays hidden while this is empty.
  donate: "",

  share: {
    title: "Jukebox — The jukebox in your pocket",
    text: "A free, open-source YouTube Music client for Android with word-timed lyrics, offline downloads, and no ads in the app."
  },

  /* ------------------------------------------------------------------------
     ADS
     provider:
       "house"    → no third-party requests. Shows a support card in each slot.
       "adsense"  → fill in adsense.client + adsense.slots below.
       "custom"   → paste any network's tag into custom.<slot>.html.
                    Use mode "iframe" for tags built on document.write
                    (Adsterra, Monetag, PropellerAds banners often are).
     Slots: top, inline, modal, mid1..mid4, prefaq, footer (+ socialBarSrc).
     Network ads load immediately — no consent prompt.
     ------------------------------------------------------------------------ */
  ads: {
    // Adsterra-ready: paste each banner's invocation code into custom.<slot>.html
    // below and ads go live on the next deploy (house card shows until then).
    provider: "custom",
    consentKey: "jukebox-ads-consent",

    // Adsterra Social Bar (sticky bar, page-level). Empty = disabled.
    socialBarSrc: "https://bicea.org/14/143b24b781c017d713a0b1b62a473e8d",

    house: {
      title: "The app is free. The ads keep it that way.",
      text: "This space is ready for a sponsor. Until then, a star on GitHub helps keep the lights on.",
      cta: "Star the repo",
      // Optional. Leave empty to send the CTA to the GitHub repo.
      // Useful for a direct sponsor: "https://sponsor.example/"
      url: ""
    },

    adsense: {
      client: "", // e.g. "ca-pub-1234567890123456"
      slots: {
        top: "",
        inline: "",
        modal: ""
      }
    },

    custom: {
      top: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      },
      inline: {
        mode: "iframe", height: 286,
        html: "<script>atOptions={'key':'b5afc153f04a9e2a596512d41f8274f9','format':'iframe','height':250,'width':300,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/b5afc153f04a9e2a596512d41f8274f9\"></script>"
      },
      modal: {
        mode: "iframe", height: 270,
        html: "<script>atOptions={'key':'b5afc153f04a9e2a596512d41f8274f9','format':'iframe','height':250,'width':300,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/b5afc153f04a9e2a596512d41f8274f9\"></script>"
      },
      mid1: {
        mode: "iframe", height: 286,
        html: "<script>atOptions={'key':'b5afc153f04a9e2a596512d41f8274f9','format':'iframe','height':250,'width':300,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/b5afc153f04a9e2a596512d41f8274f9\"></script>"
      },
      mid2: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      },
      mid3: {
        mode: "iframe", height: 286,
        html: "<script>atOptions={'key':'b5afc153f04a9e2a596512d41f8274f9','format':'iframe','height':250,'width':300,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/b5afc153f04a9e2a596512d41f8274f9\"></script>"
      },
      mid4: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      },
      prefaq: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      },
      footer: {
        mode: "iframe", height: 286,
        html: "<script>atOptions={'key':'b5afc153f04a9e2a596512d41f8274f9','format':'iframe','height':250,'width':300,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/b5afc153f04a9e2a596512d41f8274f9\"></script>"
      },
      mid0: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      },
      top2: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      },
      mid8: {
        mode: "iframe", height: 286,
        html: "<script>atOptions={'key':'b5afc153f04a9e2a596512d41f8274f9','format':'iframe','height':250,'width':300,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/b5afc153f04a9e2a596512d41f8274f9\"></script>"
      },
      postfaq: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      },
      sticky: {
        mode: "iframe", height: 50,
        html: "<script>atOptions={'key':'f1fc7ee42267ce6a458a21e22cbd40ce','format':'iframe','height':50,'width':320,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/f1fc7ee42267ce6a458a21e22cbd40ce\"></script>"
      },
      x1: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      },
      x2: {
        mode: "iframe", height: 286,
        html: "<script>atOptions={'key':'b5afc153f04a9e2a596512d41f8274f9','format':'iframe','height':250,'width':300,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/b5afc153f04a9e2a596512d41f8274f9\"></script>"
      },
      x3: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      },
      x4: {
        mode: "iframe", height: 286,
        html: "<script>atOptions={'key':'b5afc153f04a9e2a596512d41f8274f9','format':'iframe','height':250,'width':300,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/b5afc153f04a9e2a596512d41f8274f9\"></script>"
      },
      x5: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      },
      x6: {
        mode: "iframe", height: 286,
        html: "<script>atOptions={'key':'b5afc153f04a9e2a596512d41f8274f9','format':'iframe','height':250,'width':300,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/b5afc153f04a9e2a596512d41f8274f9\"></script>"
      },
      sec1: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      },
      sec2: {
        mode: "iframe", height: 286,
        html: "<script>atOptions={'key':'b5afc153f04a9e2a596512d41f8274f9','format':'iframe','height':250,'width':300,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/b5afc153f04a9e2a596512d41f8274f9\"></script>"
      },
      sec3: {
        mode: "iframe", height: 118,
        html: "<script>atOptions={'key':'1e43d70f703d5d0548940648099f6459','format':'iframe','height':90,'width':728,'params':{}};</script><script data-cfasync=\"false\" src=\"https://bicea.org/22/1e43d70f703d5d0548940648099f6459\"></script>"
      }
    }
  }
};
