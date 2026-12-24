/* ==========================================================================
   JUKEBOX TRUST + PRESS UTILITIES
   Copy buttons and the local APK checksum checker. No network requests, no
   dependencies, and every control is hidden until JavaScript is available.
   ========================================================================== */

(function () {
  "use strict";

  function $(selector, scope) {
    return (scope || document).querySelector(selector);
  }

  function $$(selector, scope) {
    return Array.from((scope || document).querySelectorAll(selector));
  }

  function ready(fn) {
    if (document.readyState === "loading") {
      document.addEventListener("DOMContentLoaded", fn, { once: true });
    } else {
      fn();
    }
  }

  function fallbackCopy(text) {
    const area = document.createElement("textarea");
    area.value = text;
    area.setAttribute("readonly", "");
    area.style.position = "fixed";
    area.style.top = "-1000px";
    area.style.left = "-1000px";
    document.body.appendChild(area);
    area.select();
    let copied = false;
    try {
      copied = document.execCommand("copy");
    } catch (error) {
      copied = false;
    }
    area.remove();
    return copied;
  }

  function copyText(text) {
    if (navigator.clipboard && window.isSecureContext) {
      return navigator.clipboard.writeText(text).then(
        function () {
          return true;
        },
        function () {
          return fallbackCopy(text);
        }
      );
    }
    return Promise.resolve(fallbackCopy(text));
  }

  function formatSize(bytes) {
    if (!Number.isFinite(bytes) || bytes <= 0) return "the file";
    if (bytes >= 1024 * 1024) {
      return (bytes / 1024 / 1024).toFixed(1) + " MB";
    }
    if (bytes >= 1024) {
      return Math.round(bytes / 1024) + " KB";
    }
    return bytes + " bytes";
  }

  function initCopyButtons() {
    const status = $("[data-copy-status]");
    const buttons = $$("[data-copy]");
    if (!buttons.length) return;

    buttons.forEach(function (button) {
      const value = button.getAttribute("data-copy");
      if (!value) return;

      // A copy button is useless without JavaScript, so keep it hidden until
      // this point instead of shipping a dead control.
      button.hidden = false;

      button.addEventListener("click", function () {
        copyText(value).then(function (copied) {
          if (!copied) {
            if (status) {
              status.textContent = "Copy failed. Select the text and copy it manually.";
            }
            return;
          }

          const label = $("[data-copy-label]", button);
          const original = label ? label.textContent : "";
          if (label) label.textContent = "Copied";
          button.classList.add("is-copied");

          if (status) {
            status.textContent =
              button.getAttribute("data-copy-message") || "Copied to clipboard.";
          }

          window.setTimeout(function () {
            if (label) label.textContent = original;
            button.classList.remove("is-copied");
          }, 1800);
        });
      });
    });
  }

  function initHashCheck() {
    const root = $("[data-hash-check]");
    if (!root) return;

    const input = $("[data-hash-input]", root);
    const status = $("[data-hash-status]", root);
    const result = $("[data-hash-result]", root);
    const computed = $("[data-hash-computed]", root);
    const expected = (root.getAttribute("data-expected") || "").toLowerCase();
    const version = root.getAttribute("data-release") || "v2.5.0";

    if (!input || !status || !expected) return;
    if (!window.crypto || !window.crypto.subtle || !window.TextEncoder) return;

    // Native file inputs cannot hash anything on their own; only reveal the
    // checker when Web Crypto is available to finish the job.
    root.hidden = false;
    let busy = false;

    input.addEventListener("change", function () {
      const file = input.files && input.files[0];

      if (!file) {
        status.className = "hash-check__status";
        status.textContent = "No file selected yet.";
        if (result) result.hidden = true;
        return;
      }

      if (busy) return;
      busy = true;
      input.disabled = true;
      if (result) result.hidden = true;
      status.className = "hash-check__status";
      status.textContent = "Reading " + formatSize(file.size) + " in your browser…";

      file
        .arrayBuffer()
        .then(function (buffer) {
          return window.crypto.subtle.digest("SHA-256", buffer);
        })
        .then(function (digest) {
          const bytes = new Uint8Array(digest);
          let hash = "";
          for (let i = 0; i < bytes.length; i += 1) {
            hash += bytes[i].toString(16).padStart(2, "0");
          }

          if (computed) computed.textContent = hash;
          if (result) result.hidden = false;

          if (hash === expected) {
            status.className = "hash-check__status is-match";
            status.textContent =
              "Match. This is the published Jukebox " + version + " APK.";
          } else {
            status.className = "hash-check__status is-mismatch";
            status.textContent =
              "No match. Do not install this file. Download it again from GitHub Releases.";
          }
        })
        .catch(function () {
          status.className = "hash-check__status is-mismatch";
          status.textContent =
            "Could not read that file. Use one of the terminal commands below.";
        })
        .finally(function () {
          busy = false;
          input.disabled = false;
        });
    });
  }

  ready(function () {
    initCopyButtons();
    initHashCheck();
  });
})();
