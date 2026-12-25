/* ==========================================================================
   JUKEBOX SITE — interactions
   Vanilla JS, no build step. Every feature degrades to a working link.
   ========================================================================== */

(function () {
  "use strict";

  const config = window.JUKEBOX_CONFIG || {};
  const appConfig = config.app || {};
  const githubConfig = config.github || {};
  const repoWebUrl = "https://github.com/" + (githubConfig.repo || "GoD444v/Jukebox");
  const pinnedReleaseTag = requestedReleaseTag();
  // A pinned beta must never fall back to the stable "latest" release when the
  // API is unavailable. Send that visitor to the tag's release page instead.
  const downloadFallback = pinnedReleaseTag
    ? repoWebUrl + "/releases/tag/" + encodeURIComponent(pinnedReleaseTag)
    : githubConfig.latestDownload || repoWebUrl + "/releases/latest";

  let resolvedDownload = downloadFallback;
  const motionQuery = window.matchMedia("(prefers-reduced-motion: reduce)");

  function prefersReducedMotion() {
    return motionQuery.matches;
  }

  // The Android app's update button opens ?download=1 (or #download). That
  // visitor already knows what they came for, so skip the intro and open the
  // 30-second gate as soon as the page is ready.
  function isUpdateLanding() {
    try {
      const params = new URLSearchParams(window.location.search);
      return params.get("download") === "1" || window.location.hash === "#download";
    } catch (error) {
      return false;
    }
  }

  // The app pins the page to the release it announced (beta or stable). The
  // tag only chooses which APK the countdown hands over; it never bypasses it.
  function requestedReleaseTag() {
    try {
      const tag = new URLSearchParams(window.location.search).get("tag") || "";
      return /^[A-Za-z0-9._-]{1,40}$/.test(tag) ? tag : "";
    } catch (error) {
      return "";
    }
  }

  function $(selector, scope) {
    return (scope || document).querySelector(selector);
  }

  function $$(selector, scope) {
    return Array.from((scope || document).querySelectorAll(selector));
  }

  function setMetaLoading(loading) {
    document.documentElement.classList.toggle("meta-pending", loading);
    $$(".github-stats, .hero-meta, .dl-meta, .download-trust, .verify-facts").forEach(function (region) {
      if (loading) {
        region.setAttribute("aria-busy", "true");
      } else {
        region.removeAttribute("aria-busy");
      }
    });
  }

  function ready(fn) {
    if (document.readyState === "loading") {
      document.addEventListener("DOMContentLoaded", fn, { once: true });
    } else {
      fn();
    }
  }

  /* ---------- Small utilities ---------- */
  let toastTimer = null;

  function showToast(message) {
    const toast = $("[data-toast]");
    if (!toast) return;
    toast.textContent = message;
    toast.classList.add("is-visible");
    window.clearTimeout(toastTimer);
    toastTimer = window.setTimeout(function () {
      toast.classList.remove("is-visible");
    }, 2800);
  }

  function setYear() {
    $$("[data-year]").forEach(function (el) {
      el.textContent = String(new Date().getFullYear());
    });
  }

  /* ---------- Mobile navigation ---------- */
  function initNav() {
    const nav = $("#site-nav");
    const toggle = $("[data-nav-toggle]");
    if (!nav || !toggle) return;

    function close() {
      if (!nav.classList.contains("is-open")) return;
      nav.classList.remove("is-open");
      toggle.setAttribute("aria-expanded", "false");
      document.body.classList.remove("nav-open");
    }

    function open() {
      nav.classList.add("is-open");
      toggle.setAttribute("aria-expanded", "true");
      document.body.classList.add("nav-open");
    }

    toggle.addEventListener("click", function () {
      if (nav.classList.contains("is-open")) {
        close();
      } else {
        open();
      }
    });

    nav.addEventListener("click", function (event) {
      if (event.target.closest("a")) close();
    });

    document.addEventListener("keydown", function (event) {
      if (event.key === "Escape" && nav.classList.contains("is-open")) {
        close();
        toggle.focus();
      }
    });

    window.addEventListener("resize", function () {
      if (window.innerWidth > 920) close();
    });
  }

  /* ---------- Reveal on scroll ---------- */
  function initReveal() {
    const targets = $$(
      ".section-head, .screens-viewport, .features-grid, .github-card, .download-card, .faq-list, .support-inner"
    );
    if (!targets.length) return;
    if (!("IntersectionObserver" in window) || window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      targets.forEach(function (el) {
        el.classList.add("is-visible");
      });
      return;
    }

    targets.forEach(function (el) {
      el.classList.add("reveal");
    });

    const observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (!entry.isIntersecting) return;
          entry.target.classList.add("is-visible");
          observer.unobserve(entry.target);
        });
      },
      { threshold: 0.08, rootMargin: "0px 0px -30px 0px" }
    );

    targets.forEach(function (el) {
      observer.observe(el);
    });
  }

  /* ---------- Hero phone: tilt + cycle ---------- */
  function initHeroPhone() {
    const button = $("[data-phone-cycle]");
    if (!button) return;

    const screens = $$("[data-phone-screen]", button);
    const dots = $$(".hero-phone-dots i");
    if (screens.length < 2) return;

    const labels = screens.map(function (img) {
      return img.getAttribute("data-phone-screen") || "screen";
    });
    const reduceMotion = prefersReducedMotion();
    let scanTimer = null;
    let index = 0;

    function show(next) {
      index = (next + screens.length) % screens.length;
      screens.forEach(function (img, i) {
        img.classList.toggle("is-active", i === index);
      });
      dots.forEach(function (dot, i) {
        dot.classList.toggle("is-active", i === index);
      });
      button.setAttribute(
        "aria-label",
        "Preview Jukebox screens. Showing the " + labels[index] + " screen."
      );
      if (!reduceMotion) {
        button.classList.remove("is-flipping");
        void button.offsetWidth;
        button.classList.add("is-flipping");
        window.clearTimeout(scanTimer);
        scanTimer = window.setTimeout(function () {
          button.classList.remove("is-flipping");
        }, 560);
      }
    }

    let tracking = false;
    let startX = 0;
    let startY = 0;
    let swiped = false;

    button.addEventListener("click", function (event) {
      event.preventDefault();
      if (swiped) {
        swiped = false;
        return;
      }
      show(index + 1);
    });

    button.addEventListener("pointerdown", function (event) {
      if (event.pointerType !== "touch") return;
      tracking = true;
      startX = event.clientX;
      startY = event.clientY;
    });

    button.addEventListener("pointerup", function (event) {
      if (!tracking) return;
      tracking = false;
      const dx = event.clientX - startX;
      const dy = event.clientY - startY;
      if (Math.abs(dx) < 38 || Math.abs(dx) < Math.abs(dy)) return;
      swiped = true;
      show(index + (dx < 0 ? 1 : -1));
      window.setTimeout(function () {
        swiped = false;
      }, 500);
    });

    button.addEventListener("pointercancel", function () {
      tracking = false;
    });

    button.addEventListener("keydown", function (event) {
      if (event.key === "ArrowRight") {
        event.preventDefault();
        show(index + 1);
      } else if (event.key === "ArrowLeft") {
        event.preventDefault();
        show(index - 1);
      }
    });

    if (prefersReducedMotion()) return;

    const wrap = button.closest(".hero-phone-wrap");
    if (!wrap) return;

    let frame = null;

    function reset() {
      if (frame) window.cancelAnimationFrame(frame);
      frame = null;
      button.style.setProperty("--phone-rx", "0deg");
      button.style.setProperty("--phone-ry", "0deg");
    }

    wrap.addEventListener("pointermove", function (event) {
      if (event.pointerType === "touch") return;
      const rect = wrap.getBoundingClientRect();
      if (!rect.width || !rect.height) return;
      const x = (event.clientX - rect.left) / rect.width - 0.5;
      const y = (event.clientY - rect.top) / rect.height - 0.5;
      if (frame) window.cancelAnimationFrame(frame);
      frame = window.requestAnimationFrame(function () {
        button.style.setProperty("--phone-ry", (x * 10).toFixed(2) + "deg");
        button.style.setProperty("--phone-rx", (-y * 8).toFixed(2) + "deg");
      });
    });

    wrap.addEventListener("pointerleave", reset);
    button.addEventListener("blur", reset);
  }

  /* ---------- Marquee: play / pause ---------- */
  function initMarquee() {
    const marquee = $("[data-marquee]");
    const toggle = $("[data-marquee-toggle]");
    if (!marquee || !toggle) return;

    if (prefersReducedMotion()) {
      marquee.classList.add("is-paused");
      toggle.hidden = true;
      return;
    }

    toggle.addEventListener("click", function () {
      const paused = marquee.classList.toggle("is-paused");
      toggle.setAttribute("aria-pressed", String(paused));
      toggle.setAttribute("aria-label", paused ? "Play scrolling text" : "Pause scrolling text");
    });
  }

  /* ---------- Word-mask headings ---------- */
  function initMasks() {
    if (prefersReducedMotion()) return;

    const headings = $$(".h2").filter(function (heading) {
      return heading.children.length === 0 && heading.textContent.trim();
    });
    if (!headings.length) return;

    headings.forEach(function (heading) {
      const words = heading.textContent.trim().split(/\s+/);
      heading.textContent = "";
      words.forEach(function (word, i) {
        const outer = document.createElement("span");
        outer.className = "word";
        outer.style.setProperty("--i", String(i));
        const inner = document.createElement("span");
        inner.className = "word__in";
        inner.textContent = word;
        outer.appendChild(inner);
        heading.appendChild(outer);
        if (i < words.length - 1) heading.appendChild(document.createTextNode(" "));
      });
      heading.classList.add("is-masked");
    });

    if (!("IntersectionObserver" in window)) {
      headings.forEach(function (heading) {
        heading.classList.add("is-unmasked");
      });
      return;
    }

    const observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (!entry.isIntersecting) return;
          entry.target.classList.add("is-unmasked");
          observer.unobserve(entry.target);
        });
      },
      { threshold: 0.18, rootMargin: "0px 0px -40px 0px" }
    );

    headings.forEach(function (heading) {
      observer.observe(heading);
    });
  }

  /* ---------- Hand-stamped numbers ---------- */
  function initKickers() {
    if (prefersReducedMotion() || !("IntersectionObserver" in window)) return;

    const numbers = $$(".kicker__num");
    if (!numbers.length) return;

    const observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (!entry.isIntersecting) return;
          const el = entry.target;
          const final = el.getAttribute("data-final") || el.textContent.trim();
          el.setAttribute("data-final", final);
          let frame = 0;
          el.classList.add("is-scrambling");
          const timer = window.setInterval(function () {
            frame += 1;
            el.textContent = String(Math.floor(Math.random() * 90) + 10);
            if (frame > 7) {
              window.clearInterval(timer);
              el.textContent = final;
              el.classList.remove("is-scrambling");
            }
          }, 55);
          observer.unobserve(el);
        });
      },
      { threshold: 0.6 }
    );

    numbers.forEach(function (number) {
      observer.observe(number);
    });
  }

  /* ---------- Draw constellation + radio waves ---------- */
  function initDrawn() {
    const targets = $$(".together-constellation, .support-tower");
    if (!targets.length) return;

    if (!("IntersectionObserver" in window) || prefersReducedMotion()) {
      targets.forEach(function (target) {
        target.classList.add("is-drawn");
      });
      return;
    }

    const observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (!entry.isIntersecting) return;
          entry.target.classList.add("is-drawn");
          observer.unobserve(entry.target);
        });
      },
      { threshold: 0.2 }
    );

    targets.forEach(function (target) {
      observer.observe(target);
    });
  }

  /* ---------- Decorative parallax ---------- */
  function initParallax() {
    if (prefersReducedMotion()) return;

    const layers = $$("[data-parallax]");
    if (!layers.length) return;

    let ticking = false;

    function update() {
      ticking = false;
      const viewport = window.innerHeight;
      layers.forEach(function (layer) {
        const rect = layer.getBoundingClientRect();
        if (rect.bottom < -160 || rect.top > viewport + 160) return;
        const speed = parseFloat(layer.getAttribute("data-parallax")) || 0.04;
        const current = layer._parallaxY || 0;
        const baseCenter = rect.top - current + rect.height / 2;
        const offset = (baseCenter - viewport / 2) * speed;
        layer._parallaxY = offset;
        layer.style.translate = "0 " + offset.toFixed(1) + "px";
      });
    }

    function requestUpdate() {
      if (ticking) return;
      ticking = true;
      window.requestAnimationFrame(update);
    }

    window.addEventListener("scroll", requestUpdate, { passive: true });
    window.addEventListener("resize", requestUpdate);
    update();
  }

  /* ---------- Pinned flight scene ---------- */
  function initFlightScene() {
    const scene = $("[data-flight]");
    if (!scene) return;

    const steps = $$("[data-flight-step]", scene);
    const screens = $$("[data-flight-screen]", scene);
    if (!steps.length) return;
    if (prefersReducedMotion()) return;

    scene.classList.add("is-enhanced");

    const alt = $("[data-flight-alt]", scene);
    const route = $("[data-flight-route]", scene);
    const routes = ["Drop", "Spin", "Pocket"];
    let ticking = false;
    let activeIndex = -1;
    let lastAlt = -1;
    let overScene = null;

    function update() {
      ticking = false;

      const viewport = window.innerHeight;
      const distance = Math.max(1, scene.offsetHeight - viewport);
      const rect = scene.getBoundingClientRect();
      const progress = Math.min(1, Math.max(0, -rect.top / distance));
      scene.style.setProperty("--p", progress.toFixed(4));

      const inScene = rect.top <= 0 && rect.bottom >= viewport;
      if (inScene !== overScene) {
        overScene = inScene;
        document.body.classList.toggle("is-in-flight", inScene);
      }

      const index = Math.min(steps.length - 1, Math.floor(progress * steps.length));
      if (index !== activeIndex) {
        activeIndex = index;
        steps.forEach(function (step, i) {
          step.classList.toggle("is-active", i === index);
        });
        screens.forEach(function (screen, i) {
          screen.classList.toggle("is-active", i === index);
        });
        if (route) route.textContent = routes[index] || routes[0];
      }

      scene.classList.toggle("is-done", progress > 0.9);

      if (alt) {
        const value = Math.round(progress * 78);
        if (value !== lastAlt) {
          lastAlt = value;
          alt.textContent = String(value).padStart(2, "0");
        }
      }
    }

    function requestUpdate() {
      if (ticking) return;
      ticking = true;
      window.requestAnimationFrame(update);
    }

    window.addEventListener("scroll", requestUpdate, { passive: true });
    window.addEventListener("resize", requestUpdate);
    update();
  }

  /* ---------- Scroll orbit + mobile progress ---------- */
  function initScrollJourney() {
    const line = $("[data-scroll-orbit]");
    const dot = $("[data-scroll-dot]");
    const bar = $("[data-scroll-progress]");
    if (!line) return;

    let length = 0;
    try {
      length = line.getTotalLength();
    } catch (error) {
      length = 0;
    }

    let ticking = false;

    function update() {
      ticking = false;
      const max = document.documentElement.scrollHeight - window.innerHeight;
      const progress = max > 0 ? Math.min(1, Math.max(0, window.scrollY / max)) : 0;
      line.style.strokeDashoffset = String(1 - progress);
      if (dot && length) {
        const point = line.getPointAtLength(progress * length);
        dot.setAttribute("cx", point.x.toFixed(2));
        dot.setAttribute("cy", point.y.toFixed(2));
      }
      if (bar) bar.style.transform = "scaleX(" + progress.toFixed(4) + ")";
    }

    function requestUpdate() {
      if (ticking) return;
      ticking = true;
      window.requestAnimationFrame(update);
    }

    window.addEventListener("scroll", requestUpdate, { passive: true });
    window.addEventListener("resize", requestUpdate);
    update();
  }

  /* ---------- Screenshot placeholders ---------- */
  function initMediaLoaders() {
    $$(".screen-card__media").forEach(function (media) {
      const img = media.querySelector("img");
      if (!img) return;

      if (img.complete && img.naturalWidth) {
        media.classList.add("is-loaded");
        return;
      }

      const timer = window.setTimeout(function () {
        if (img.complete && img.naturalWidth) return;
        media.classList.add("is-loading");
        media.setAttribute("aria-busy", "true");
      }, 150);

      function done() {
        window.clearTimeout(timer);
        media.classList.remove("is-loading");
        media.classList.add("is-loaded");
        media.removeAttribute("aria-busy");
      }

      img.addEventListener("load", done, { once: true });
      img.addEventListener("error", done, { once: true });
    });
  }

  /* ---------- Download demo ring ---------- */
  function initDownloadRing() {
    const ring = $("[data-download-ring]");
    if (!ring) return;

    const label = ring.querySelector("span");
    const target = 78;

    if (prefersReducedMotion()) return;

    function set(value) {
      ring.style.setProperty("--p", value.toFixed(1) + "%");
      if (label) label.textContent = Math.round(value) + "%";
    }

    set(0);

    if (!("IntersectionObserver" in window)) {
      set(target);
      return;
    }

    let started = false;
    const observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (!entry.isIntersecting || started) return;
          started = true;
          observer.unobserve(ring);

          const start = performance.now();
          const duration = 1250;

          function tick(now) {
            const t = Math.min(1, (now - start) / duration);
            const eased = 1 - Math.pow(1 - t, 3);
            set(target * eased);
            if (t < 1) {
              window.requestAnimationFrame(tick);
            } else {
              set(target);
            }
          }

          window.requestAnimationFrame(tick);
        });
      },
      { threshold: 0.6 }
    );

    observer.observe(ring);
  }

  /* ---------- Screenshot carousel ---------- */
  function initCarousel() {
    const track = $("[data-carousel-track]");
    if (!track) return;

    const prev = $("[data-carousel-prev]");
    const next = $("[data-carousel-next]");
    const progress = $("[data-carousel-progress]");
    const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    const behavior = reduceMotion ? "auto" : "smooth";
    let frame = null;

    function gap() {
      const styles = window.getComputedStyle(track);
      const raw = styles.columnGap || styles.gap || "22px";
      return parseFloat(raw) || 22;
    }

    function step() {
      const card = track.querySelector(".screen-card");
      return card ? card.getBoundingClientRect().width + gap() : 320;
    }

    function update() {
      const max = track.scrollWidth - track.clientWidth;
      if (prev) prev.disabled = track.scrollLeft <= 2;
      if (next) next.disabled = track.scrollLeft >= max - 2;
      if (progress) {
        const ratio = max > 0 ? Math.min(1, Math.max(0, track.scrollLeft / max)) : 0;
        progress.style.transform = "scaleX(" + ratio.toFixed(4) + ")";
      }
    }

    if (prev) {
      prev.addEventListener("click", function () {
        track.scrollBy({ left: -step(), behavior: behavior });
      });
    }

    if (next) {
      next.addEventListener("click", function () {
        track.scrollBy({ left: step(), behavior: behavior });
      });
    }

    track.addEventListener(
      "scroll",
      function () {
        if (frame) window.cancelAnimationFrame(frame);
        frame = window.requestAnimationFrame(update);
      },
      { passive: true }
    );

    window.addEventListener("resize", update);
    update();

    track.addEventListener("keydown", function (event) {
      if (event.key === "ArrowRight") {
        event.preventDefault();
        track.scrollBy({ left: step(), behavior: behavior });
      } else if (event.key === "ArrowLeft") {
        event.preventDefault();
        track.scrollBy({ left: -step(), behavior: behavior });
      }
    });

    let pointerDown = false;
    let startX = 0;
    let startScroll = 0;

    track.addEventListener("pointerdown", function (event) {
      if (event.pointerType !== "mouse" || event.button !== 0) return;
      pointerDown = true;
      startX = event.clientX;
      startScroll = track.scrollLeft;
      track.classList.add("is-dragging");
      try {
        track.setPointerCapture(event.pointerId);
      } catch (error) {
        /* Pointer capture is a nice-to-have. */
      }
    });

    track.addEventListener("pointermove", function (event) {
      if (!pointerDown) return;
      const delta = event.clientX - startX;
      if (Math.abs(delta) > 3) {
        track.scrollLeft = startScroll - delta;
      }
    });

    function endDrag() {
      pointerDown = false;
      track.classList.remove("is-dragging");
    }

    track.addEventListener("pointerup", endDrag);
    track.addEventListener("pointercancel", endDrag);
    track.addEventListener("pointerleave", endDrag);
  }

  /* ---------- FAQ accordion ---------- */
  function initFaq() {
    const items = $$(".faq-item");
    if (!items.length) return;

    items.forEach(function (item) {
      item.addEventListener("toggle", function () {
        if (!item.open) return;
        items.forEach(function (other) {
          if (other !== item) other.open = false;
        });
      });
    });
  }

  /* ---------- Download dialog ---------- */
  function initDownloadDialog() {
    const dialog = $("#download-dialog");
    if (!dialog) return;

    const timer = $("[data-dl-timer]", dialog);
    const ready = $("[data-dl-ready]", dialog);
    const count = $("[data-dl-count]", dialog);
    const dial = $("[data-dl-dial]", dialog);
    const downloadLink = $("[data-dl-link]", dialog);
    const title = $("#dl-title", dialog);
    const description = $("#dl-desc", dialog);
    const closeButton = $("[data-dl-close]", dialog);
    const duration = 30;

    let remaining = duration;
    let interval = null;
    let autoTimer = null;

    function clearTimers() {
      if (interval) window.clearInterval(interval);
      if (autoTimer) window.clearTimeout(autoTimer);
      interval = null;
      autoTimer = null;
    }

    function setDial(percent) {
      if (dial) dial.style.setProperty("--p", String(percent));
    }

    function reset() {
      clearTimers();
      remaining = duration;
      dialog.classList.remove("is-ready");
      if (count) {
        count.textContent = String(duration);
        count.classList.remove("is-flip");
      }
      setDial(0);
      if (timer) timer.hidden = false;
      if (ready) ready.hidden = true;
      if (title) title.textContent = "Preparing your download";
      if (description) {
        description.textContent = "The timer keeps this site online. Your APK is served straight from GitHub.";
      }
      if (downloadLink) downloadLink.href = resolvedDownload;
    }

    function complete() {
      clearTimers();
      dialog.classList.add("is-ready");
      if (timer) timer.hidden = true;
      if (ready) ready.hidden = false;
      if (count) count.textContent = "0";
      setDial(100);
      if (title) title.textContent = "Your download is ready";
      if (description) {
        description.textContent = "If the download did not start automatically, tap the button below.";
      }
      if (downloadLink) {
        downloadLink.href = resolvedDownload;
        try {
          downloadLink.focus({ preventScroll: true });
        } catch (error) {
          /* Older browsers ignore focus options. */
        }
      }

      autoTimer = window.setTimeout(function () {
        if (!resolvedDownload) return;
        window.location.href = resolvedDownload;
      }, 1100);
    }

    function tick() {
      remaining -= 1;
      if (remaining <= 0) {
        complete();
        return;
      }
      if (count) {
        count.textContent = String(remaining);
        count.classList.remove("is-flip");
        void count.offsetWidth;
        count.classList.add("is-flip");
      }
      setDial(((duration - remaining) / duration) * 100);
    }

    function openDialog() {
      reset();
      if (typeof dialog.showModal === "function") {
        if (!dialog.open) dialog.showModal();
      } else {
        window.location.href = resolvedDownload;
        return;
      }
      document.body.classList.add("modal-open");
      if (window.JukeboxAds) window.JukeboxAds.refresh("modal");
      interval = window.setInterval(tick, 1000);
    }

    function closeDialog() {
      clearTimers();
      if (dialog.open) dialog.close();
      document.body.classList.remove("modal-open");
    }

    $$("[data-download]").forEach(function (link) {
      link.addEventListener("click", function (event) {
        if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) {
          return;
        }
        event.preventDefault();
        openDialog();
      });
    });

    if (closeButton) closeButton.addEventListener("click", closeDialog);

    dialog.addEventListener("click", function (event) {
      if (event.target === dialog) closeDialog();
    });

    dialog.addEventListener("close", function () {
      clearTimers();
      document.body.classList.remove("modal-open");
    });

    dialog.addEventListener("cancel", function () {
      clearTimers();
    });

    if (isUpdateLanding()) {
      window.setTimeout(openDialog, 120);
    }
  }

  /* ---------- Share ---------- */
  function initShare() {
    $$("[data-share]").forEach(function (button) {
      button.addEventListener("click", async function () {
        const shareConfig = config.share || {};
        const url = window.location.href.split("#")[0];
        const data = {
          title: shareConfig.title || document.title,
          text: shareConfig.text || "",
          url: url
        };

        if (navigator.share) {
          try {
            await navigator.share(data);
            return;
          } catch (error) {
            if (error && error.name === "AbortError") return;
          }
        }

        try {
          await navigator.clipboard.writeText(url);
          showToast("Link copied");
          return;
        } catch (error) {
          /* Fall through to the old clipboard path. */
        }

        try {
          const input = document.createElement("textarea");
          input.value = url;
          input.setAttribute("readonly", "");
          input.style.position = "fixed";
          input.style.opacity = "0";
          document.body.appendChild(input);
          input.select();
          document.execCommand("copy");
          input.remove();
          showToast("Link copied");
        } catch (error) {
          showToast("Copy the URL from your address bar");
        }
      });
    });
  }

  /* ---------- Optional donate link ---------- */
  function initDonate() {
    const url = config.donate;
    if (!url || !/^https?:\/\//i.test(url)) return;
    $$("[data-donate]").forEach(function (link) {
      link.href = url;
      link.hidden = false;
    });
  }

  /* ---------- Ad consent ---------- */
  function initConsent() {
    const resetButtons = $$("[data-reset-consent]");
    resetButtons.forEach(function (button) {
      button.addEventListener("click", function () {
        try {
          window.localStorage.removeItem((config.ads && config.ads.consentKey) || "jukebox-ads-consent");
        } catch (error) {
          /* Ignore. */
        }
        window.location.reload();
      });
    });

    const banner = $("#consent");
    if (!banner || !window.JukeboxAds) return;

    // House ads use no cookies, so there is no ad choice to edit.
    if (!window.JukeboxAds.needsConsent()) {
      resetButtons.forEach(function (button) {
        button.hidden = true;
      });
    }

    if (window.JukeboxAds.needsConsent() && !window.JukeboxAds.getConsent()) {
      banner.hidden = false;
    }

    $$("[data-consent]", banner).forEach(function (button) {
      button.addEventListener("click", function () {
        window.JukeboxAds.setConsent(button.getAttribute("data-consent"));
        banner.hidden = true;
      });
    });
  }

  /* ---------- GitHub metadata ---------- */
  function initGitHubStats() {
    if (!document.querySelector("[data-github-stars], [data-release-version]")) return;
    const repo = githubConfig.repo || "GoD444v/Jukebox";
    const pinnedTag = requestedReleaseTag();
    const cacheKey = "jukebox-github-cache-v1" + (pinnedTag ? ":" + pinnedTag : "");
    const cacheTtl = 60 * 60 * 1000;

    function applyRelease(release) {
      if (!release || !release.tag_name) return;
      const version = release.tag_name;
      $$("[data-release-version]").forEach(function (el) {
        el.textContent = version;
      });

      const assets = Array.isArray(release.assets) ? release.assets : [];
      const apk = assets.find(function (asset) {
        return /\.apk$/i.test(asset.name || "");
      });

      if (apk && /^https:\/\//i.test(apk.browser_download_url || "")) {
        resolvedDownload = apk.browser_download_url;
        if (apk.size) {
          const megabytes = Math.max(1, Math.round(apk.size / 1024 / 1024));
          $$("[data-release-size]").forEach(function (el) {
            el.textContent = megabytes + " MB";
          });
        }

        // GitHub publishes the SHA-256 digest alongside the release asset. Use it
        // to keep the homepage verification strip current without hardcoding a
        // new hash on every release.
        const digest = typeof apk.digest === "string" ? apk.digest.replace(/^sha256:/i, "") : "";
        if (/^[a-f0-9]{64}$/i.test(digest)) {
          $$("[data-release-sha]").forEach(function (el) {
            el.textContent = digest.toLowerCase();
          });
        }
      }

      if (typeof release.html_url === "string" && /^https:\/\//i.test(release.html_url)) {
        $$("[data-release-notes]").forEach(function (link) {
          link.href = release.html_url;
        });
      }

      $$("[data-download], [data-dl-link]").forEach(function (link) {
        link.href = resolvedDownload;
      });
    }

    function applyRepo(info) {
      if (!info) return;
      if (typeof info.stargazers_count === "number") {
        $$("[data-github-stars]").forEach(function (el) {
          el.textContent = info.stargazers_count.toLocaleString("en-US");
        });
      }
      if (typeof info.forks_count === "number") {
        $$("[data-github-forks]").forEach(function (el) {
          el.textContent = info.forks_count.toLocaleString("en-US");
        });
      }
    }

    // Total release downloads (Echo-style stat): sum every asset's
    // download_count across all published releases. The HTML carries a
    // static fallback, so a failed/rate-limited fetch keeps that value.
    function applyDownloadTotal(total) {
      const text = total.toLocaleString("en-US") + (total >= 1000 ? "+" : "");
      $$("[data-downloads-count]").forEach(function (el) {
        el.textContent = text;
      });
    }

    function applyDownloadCount(releases) {
      if (!Array.isArray(releases)) return null;
      let total = 0;
      releases.forEach(function (release) {
        const assets = Array.isArray(release.assets) ? release.assets : [];
        assets.forEach(function (asset) {
          if (typeof asset.download_count === "number") total += asset.download_count;
        });
      });
      applyDownloadTotal(total);
      return total;
    }

    function readCache() {
      try {
        const raw = window.localStorage.getItem(cacheKey);
        if (!raw) return null;
        const parsed = JSON.parse(raw);
        if (!parsed || typeof parsed.ts !== "number") return null;
        return parsed;
      } catch (error) {
        return null;
      }
    }

    function writeCache(data) {
      try {
        window.localStorage.setItem(cacheKey, JSON.stringify(Object.assign({ ts: Date.now() }, data)));
      } catch (error) {
        /* Storage can be unavailable. */
      }
    }

    async function fetchJson(url) {
      const controller = new AbortController();
      const timeout = window.setTimeout(function () {
        controller.abort();
      }, 7000);
      try {
        const response = await fetch(url, {
          signal: controller.signal,
          headers: { Accept: "application/vnd.github+json" }
        });
        if (!response.ok) throw new Error("GitHub request failed: " + response.status);
        return await response.json();
      } finally {
        window.clearTimeout(timeout);
      }
    }

    const cached = readCache();
    if (cached && Date.now() - cached.ts < cacheTtl) {
      applyRelease(cached.release);
      applyRepo(cached.repo);
      if (typeof cached.downloads === "number") applyDownloadTotal(cached.downloads);
      return;
    }

    const repoUrl = "https://api.github.com/repos/" + repo;
    const releaseUrl = pinnedTag
      ? repoUrl + "/releases/tags/" + encodeURIComponent(pinnedTag)
      : repoUrl + "/releases/latest";

    setMetaLoading(true);
    const wantsDownloads = !!document.querySelector("[data-downloads-count]");
    Promise.allSettled([
      fetchJson(repoUrl),
      fetchJson(releaseUrl),
      wantsDownloads ? fetchJson(repoUrl + "/releases?per_page=100") : Promise.resolve(null)
    ]).then(function (results) {
      const info = results[0].status === "fulfilled" ? results[0].value : null;
      const release = results[1].status === "fulfilled" ? results[1].value : null;
      const releases = results[2].status === "fulfilled" ? results[2].value : null;
      applyRepo(info);
      applyRelease(release);
      const downloads = applyDownloadCount(releases);
      if (info || release || downloads !== null) {
        writeCache({ repo: info, release: release, downloads: downloads });
      }
    }).finally(function () {
      setMetaLoading(false);
    });
  }

  /* ---------- Section spy ---------- */
  function initSectionSpy() {
    const links = $$(".site-nav .nav-link");
    if (!links.length || !("IntersectionObserver" in window)) return;

    const pairs = links.map(function (link) {
      const href = link.getAttribute("href") || "";
      const section = href.charAt(0) === "#" ? document.getElementById(href.slice(1)) : null;
      return section ? { link: link, section: section } : null;
    }).filter(Boolean);
    if (!pairs.length) return;

    let current = null;

    function activate(link) {
      if (link === current) return;
      current = link;
      links.forEach(function (item) {
        const on = item === link;
        item.classList.toggle("is-active", on);
        if (on) {
          item.setAttribute("aria-current", "location");
        } else {
          item.removeAttribute("aria-current");
        }
      });
    }

    const observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (!entry.isIntersecting) return;
          const pair = pairs.find(function (item) {
            return item.section === entry.target;
          });
          if (pair) activate(pair.link);
        });
      },
      { rootMargin: "-42% 0px -52% 0px", threshold: 0 }
    );

    pairs.forEach(function (pair) {
      observer.observe(pair.section);
    });
  }

  /* ---------- Back to top ---------- */
  function initToTop() {
    const button = $("[data-to-top]");
    if (!button) return;
    const brand = $(".brand");
    const footer = $(".site-footer");

    let ticking = false;

    function sync() {
      const footerVisible = footer
        ? footer.getBoundingClientRect().top < window.innerHeight
        : false;
      const show =
        !footerVisible &&
        window.scrollY > Math.min(1400, window.innerHeight * 1.6);
      button.classList.toggle("is-visible", show);
      button.tabIndex = show ? 0 : -1;
      button.setAttribute("aria-hidden", show ? "false" : "true");
      ticking = false;
    }

    function onScroll() {
      if (ticking) return;
      ticking = true;
      window.requestAnimationFrame(sync);
    }

    button.addEventListener("click", function () {
      window.scrollTo({
        top: 0,
        behavior: prefersReducedMotion() ? "auto" : "smooth"
      });
      if (brand) {
        window.setTimeout(function () {
          brand.focus({ preventScroll: true });
        }, prefersReducedMotion() ? 0 : 450);
      }
    });

    window.addEventListener("scroll", onScroll, { passive: true });
    sync();
  }

  /* ---------- Intro cleanup ---------- */
  function initIntro() {
    const intro = $("[data-intro]");
    if (!intro) return;
    const root = document.documentElement;

    function clear() {
      root.classList.remove("intro-pending");
      root.classList.add("intro-done");
      intro.setAttribute("hidden", "");
    }

    if (isUpdateLanding()) {
      clear();
      return;
    }

    if (!root.classList.contains("intro-pending")) {
      intro.setAttribute("hidden", "");
      return;
    }

    window.setTimeout(clear, 3400);
    window.addEventListener("pointerdown", clear, { once: true, passive: true });
    window.addEventListener("keydown", clear, { once: true });
  }

  /* ---------- Start ---------- */
  ready(function () {
    setYear();
    initIntro();
    initNav();
    initSectionSpy();
    initToTop();
    initReveal();
    initHeroPhone();
    initMarquee();
    initMasks();
    initKickers();
    initDrawn();
    initParallax();
    initFlightScene();
    initScrollJourney();
    initMediaLoaders();
    initDownloadRing();
    initCarousel();
    initFaq();
    initDownloadDialog();
    initShare();
    initDonate();
    initConsent();
    initGitHubStats();
  });
})();
