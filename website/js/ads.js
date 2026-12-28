/* ==========================================================================
   JUKEBOX ADS
   A tiny, dependency-free ad slot renderer with a consent gate.
   Providers: "house" (default), "adsense", "custom" (any HTML/JS tag).
   ========================================================================== */

(function () {
  "use strict";

  const siteConfig = window.JUKEBOX_CONFIG || {};
  const adConfig = siteConfig.ads || {};
  const provider = adConfig.provider || "house";
  const consentKey = adConfig.consentKey || "jukebox-ads-consent";
  const slotNames = ["top", "inline", "modal", "mid1", "mid2", "mid3", "mid4", "prefaq", "footer", "mid0", "top2", "mid8", "postfaq", "sticky", "x1", "x2", "x3", "x4", "x5", "x6", "sec1", "sec2", "sec3"];
  const slotElements = new Map();
  const renderTokens = new Map();
  let adsensePromise = null;
  let started = false;

  function getConsent() {
    try {
      return window.localStorage.getItem(consentKey);
    } catch (error) {
      return null;
    }
  }

  function setConsent(value) {
    try {
      window.localStorage.setItem(consentKey, value);
    } catch (error) {
      /* Private mode can refuse storage; the page still works. */
    }
    renderAll();
    document.dispatchEvent(new CustomEvent("jukebox:consent", { detail: value }));
  }

  function adsenseConfigured() {
    const client = adConfig.adsense && adConfig.adsense.client;
    return typeof client === "string" && /^ca-pub-\d{8,}$/.test(client);
  }

  function customFor(name) {
    const custom = adConfig.custom || {};
    return custom[name] || null;
  }

  function customConfigured(name) {
    const custom = customFor(name);
    if (!custom) return false;
    if (typeof custom === "string") return custom.trim().length > 0;
    return typeof custom.html === "string" && custom.html.trim().length > 0;
  }

  function usesNetwork() {
    if (provider === "adsense") return adsenseConfigured();
    if (provider === "custom") return slotNames.some(customConfigured) || !!adConfig.socialBarSrc;
    return false;
  }

  // Page-level units (Adsterra Social Bar) run in the page context, not in a
  // slot iframe. No consent gate: loads on page init like the banners.
  function renderSocialBar() {
    const src = adConfig.socialBarSrc;
    if (!src || document.querySelector("script[data-jukebox-socialbar]")) return;
    const script = document.createElement("script");
    script.async = true;
    script.dataset.cfasync = "false";
    script.dataset.jukeboxSocialbar = "true";
    script.src = src;
    document.body.appendChild(script);
  }

  function activeProvider(name) {
    if (provider === "adsense" && adsenseConfigured()) return "adsense";
    if (provider === "custom" && customConfigured(name)) return "custom";
    return "house";
  }

  function nextToken(name) {
    const token = (renderTokens.get(name) || 0) + 1;
    renderTokens.set(name, token);
    return token;
  }

  function makeIcon(id, className) {
    const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("class", className || "icon");
    svg.setAttribute("aria-hidden", "true");
    const use = document.createElementNS("http://www.w3.org/2000/svg", "use");
    use.setAttribute("href", "#" + id);
    svg.appendChild(use);
    return svg;
  }

  function houseAd() {
    const house = adConfig.house || {};
    const wrapper = document.createElement("div");
    wrapper.className = "house-ad";

    const badge = document.createElement("div");
    badge.className = "house-ad__badge";
    badge.appendChild(makeIcon("i-radio"));

    const text = document.createElement("div");
    text.className = "house-ad__text";
    const title = document.createElement("strong");
    title.textContent = house.title || "The app is free. The ads keep it that way.";
    const copy = document.createElement("span");
    copy.textContent = house.text || "This space is ready for a sponsor. Until then, a star on GitHub helps keep the lights on.";
    text.append(title, copy);

    const ctaUrl =
      house.url ||
      (siteConfig.github && siteConfig.github.url) ||
      "https://github.com/GoD444v/Jukebox";

    const cta = document.createElement("a");
    cta.className = "btn btn--yellow btn--sm";
    cta.href = ctaUrl;
    if (/^https?:/i.test(ctaUrl)) {
      cta.target = "_blank";
      cta.rel = "noopener";
    }
    cta.textContent = house.cta || "Star the repo";

    wrapper.append(badge, text, cta);
    return wrapper;
  }

  function loadAdsense() {
    if (adsensePromise) return adsensePromise;
    const client = adConfig.adsense && adConfig.adsense.client;
    if (!adsenseConfigured()) return Promise.reject(new Error("AdSense is not configured"));

    adsensePromise = new Promise(function (resolve, reject) {
      if (window.adsbygoogle) {
        resolve();
        return;
      }

      const existing = document.querySelector("script[data-jukebox-adsense]");
      if (existing) {
        existing.addEventListener("load", function () { resolve(); }, { once: true });
        existing.addEventListener("error", function () { reject(new Error("AdSense failed")); }, { once: true });
        return;
      }

      const script = document.createElement("script");
      script.async = true;
      script.dataset.jukeboxAdsense = "true";
      script.src = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=" + encodeURIComponent(client);
      script.addEventListener("load", function () { resolve(); }, { once: true });
      script.addEventListener("error", function () { reject(new Error("AdSense failed")); }, { once: true });
      document.head.appendChild(script);
    });

    return adsensePromise;
  }

  function renderAdsense(name, body, token) {
    loadAdsense()
      .then(function () {
        if (renderTokens.get(name) !== token) return;
        const slotId = adConfig.adsense && adConfig.adsense.slots && adConfig.adsense.slots[name];
        if (!slotId) {
          body.replaceChildren(houseAd());
          return;
        }

        const ins = document.createElement("ins");
        ins.className = "adsbygoogle";
        ins.style.display = "block";
        ins.style.width = "100%";
        ins.dataset.adClient = adConfig.adsense.client;
        ins.dataset.adSlot = slotId;
        ins.dataset.adFormat = "auto";
        ins.dataset.fullWidthResponsive = "true";
        body.appendChild(ins);

        try {
          (window.adsbygoogle = window.adsbygoogle || []).push({});
        } catch (error) {
          body.replaceChildren(houseAd());
        }
      })
      .catch(function () {
        if (renderTokens.get(name) === token && body.childElementCount === 0) {
          body.replaceChildren(houseAd());
        }
      });
  }

  function injectHtml(html, container) {
    const template = document.createElement("template");
    template.innerHTML = html.trim();
    const scripts = Array.from(template.content.querySelectorAll("script"));
    container.appendChild(template.content);

    scripts.forEach(function (oldScript) {
      const script = document.createElement("script");
      Array.from(oldScript.attributes).forEach(function (attribute) {
        script.setAttribute(attribute.name, attribute.value);
      });
      script.textContent = oldScript.textContent;
      oldScript.replaceWith(script);
    });
  }

  function renderCustom(name, body) {
    const custom = customFor(name);
    const html = typeof custom === "string" ? custom : custom.html;
    const mode = typeof custom === "object" && custom.mode ? custom.mode : "html";
    const height = (typeof custom === "object" && Number(custom.height)) || 118;

    if (mode === "iframe") {
      const iframe = document.createElement("iframe");
      iframe.title = "Advertisement";
      iframe.style.width = "100%";
      iframe.style.height = height + "px";
      iframe.style.border = "0";
      iframe.setAttribute("scrolling", "no");
      iframe.srcdoc =
        "<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
        "<style>html,body{margin:0;padding:0;background:transparent;overflow:hidden}img{max-width:100%;height:auto}</style>" +
        "</head><body>" + html + "</body></html>";

      iframe.addEventListener("load", function () {
        let timers = [];
        const fit = function () {
          try {
            const doc = iframe.contentDocument;
            if (!doc || !doc.body) return;
            const measured = Math.max(doc.documentElement.scrollHeight, doc.body.scrollHeight);
            if (measured > 20 && measured < 800) {
              iframe.style.height = measured + "px";
            }
          } catch (error) {
            /* Cross-origin tags keep their configured height. */
          }
        };
        fit();
        timers.push(window.setTimeout(fit, 600));
        timers.push(window.setTimeout(fit, 1600));
        if (window.ResizeObserver) {
          try {
            const observer = new ResizeObserver(fit);
            observer.observe(iframe.contentDocument.body);
          } catch (error) {
            /* Ignore; the fixed height is enough. */
          }
        }
        window.addEventListener("pagehide", function () {
          timers.forEach(window.clearTimeout);
          timers = [];
        }, { once: true });
      });

      body.appendChild(iframe);
      return;
    }

    injectHtml(html, body);
  }

  function renderSlot(name) {
    const slot = slotElements.get(name);
    if (!slot) return;
    const body = slot.querySelector(".ad-body");
    if (!body) return;

    const token = nextToken(name);
    body.replaceChildren();

    const chosen = activeProvider(name);
    // No consent gate: configured network ads render immediately (3 banners only).
    const renderedProvider = chosen;
    slot.setAttribute("data-provider", renderedProvider);

    if (renderedProvider === "house") {
      body.appendChild(houseAd());
      return;
    }

    if (chosen === "adsense") {
      renderAdsense(name, body, token);
      return;
    }

    renderCustom(name, body);
  }

  function renderAll() {
    slotNames.forEach(renderSlot);
    renderSocialBar();
  }

  function init() {
    if (started) return;
    started = true;
    document.querySelectorAll(".ad-slot[data-ad-slot]").forEach(function (slot) {
      const name = slot.getAttribute("data-ad-slot");
      if (name && !slotElements.has(name)) {
        slotElements.set(name, slot);
        renderSlot(name);
      }
    });
    renderSocialBar();
  }

  function refresh(name) {
    if (!started) init();
    renderSlot(name);
  }

  window.JukeboxAds = {
    init: init,
    refresh: refresh,
    setConsent: setConsent,
    getConsent: getConsent,
    usesNetwork: usesNetwork,
    needsConsent: usesNetwork
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init, { once: true });
  } else {
    init();
  }
})();
