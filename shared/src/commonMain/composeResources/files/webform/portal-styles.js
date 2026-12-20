// NoctuSpace-Temps: a hidden window of the volunteer space to pick another look, with a
// light-speed jump between two looks. The looks themselves are plain CSS (portal-styles.css),
// switched by <html data-style="…">; the choice stays on the device (localStorage "ns-style").

const KEY = "ns-style";

/** k: value of data-style ("now" is the base look, no attribute). bg: browser bar colour. tint: star colours of the jump. */
export const STYLES = [
  { k: "now", name: "Origine", bg: null, tint: ["#ffb59f", "#a8d2f3"] },
  { k: "aff", name: "Affiche de nuit", bg: "#0d0e11", tint: ["#ff5b37", "#f3f1ec"] },
  { k: "sui", name: "Suisse", bg: "#f4f3ef", tint: ["#e30613", "#f4f3ef"] },
  { k: "edi", name: "Éditorial", bg: "#f3ede2", tint: ["#f3ede2", "#d9765f"] },
  { k: "bru", name: "Brut", bg: "#f4f0e6", tint: ["#ffd91a", "#ff8ad1"] },
  { k: "aur", name: "Aurore", bg: "#0a0a14", tint: ["#7b4dff", "#ff3d9a", "#17c3e6"] },
  { k: "blo", name: "Blocs", bg: "#2742f5", tint: ["#5b74ff", "#cdf56a", "#ff6a3d"] },
  { k: "sil", name: "Silence", bg: "#ffffff", tint: ["#ffffff"] },
];
const byKey = Object.fromEntries(STYLES.map((s) => [s.k, s]));
const REDUCED = window.matchMedia("(prefers-reduced-motion: reduce)");

/** Adds the sheet of the looks' typefaces once (portal-style-boot.js does it when a look is already active). */
function loadFonts() {
  if (document.getElementById("nst-fonts")) return;
  const link = document.createElement("link");
  link.rel = "stylesheet";
  link.id = "nst-fonts";
  link.href = "/portal-style-fonts.css?v=nst-2";
  document.head.append(link);
}

export function currentStyle() {
  const k = document.documentElement.getAttribute("data-style");
  return byKey[k] ? k : "now";
}

function paintBrowserBar() {
  const style = byKey[currentStyle()];
  if (!style.bg) return;
  document.querySelector('meta[name="theme-color"]')?.setAttribute("content", style.bg);
}

/** Applies a look now and remembers it. The animated background re-reads its colours on "nl-themechange". */
export function setStyle(k) {
  const root = document.documentElement;
  const style = byKey[k] || byKey.now;
  try {
    if (style.k === "now") localStorage.removeItem(KEY);
    else localStorage.setItem(KEY, style.k);
  } catch {
    /* private mode: the look still applies to this page */
  }
  if (style.k === "now") {
    root.removeAttribute("data-style");
    // theme.js puts the light / dark colours back and tells the background.
    if (window.NoctuTheme) window.NoctuTheme.set(window.NoctuTheme.pref());
  } else {
    loadFonts();
    root.setAttribute("data-style", style.k);
    paintBrowserBar();
    window.dispatchEvent(new CustomEvent("nl-themechange", { detail: { theme: window.NoctuTheme?.current() } }));
  }
  // The background canvas was hidden or shown: let it measure itself again.
  window.dispatchEvent(new Event("resize"));
}

// theme.js repaints the browser bar when the device switches light / dark: keep the look's colour.
window.addEventListener("nl-themechange", paintBrowserBar);
paintBrowserBar();

function h(tag, attrs = {}, ...children) {
  const node = document.createElement(tag);
  for (const [name, value] of Object.entries(attrs)) {
    if (value == null || value === false) continue;
    if (name === "class") node.className = value;
    else if (name === "text") node.textContent = value;
    else node.setAttribute(name, value === true ? "" : value);
  }
  node.append(...children.filter(Boolean));
  return node;
}

/** Five quick presses on `target` call `open`: the secret way in. */
export function armSecret(target, open) {
  if (!target) return;
  let count = 0;
  let last = 0;
  target.addEventListener("click", () => {
    const now = Date.now();
    count = now - last < 600 ? count + 1 : 1;
    last = now;
    if (count >= 5) {
      count = 0;
      open();
    }
  });
}

let openDialog = null;

/**
 * Opens the choice window: an ordinary window of the space with one row per look. `t` is the
 * portal's translate function; `onChange` runs after a look is applied (the page lays itself
 * out again, since type sizes changed).
 */
export function openStylePicker({ t, onChange = () => {} }) {
  if (openDialog) return;
  loadFonts();
  const here = currentStyle();
  let idx = Math.max(0, STYLES.findIndex((s) => s.k === here));
  let busy = false;

  const rows = STYLES.map((s) =>
    h("button", { type: "button", class: "nst-row", role: "radio", "data-k": s.k },
      h("span", { class: "nst-sw", "aria-hidden": "true" }),
      h("span", { class: "nst-txt" },
        h("b", { class: `nst-f-${s.k}`, text: s.name }),
        h("small", { text: t(`nstTag_${s.k}`) })),
      s.k === here ? h("span", { class: "nst-here", role: "img", "aria-label": t("nstHere") }) : null));
  const go = h("button", { type: "button", class: "primary" });
  const close = h("button", { type: "button", class: "icon-btn", "aria-label": t("close"), text: "✕" });
  const dialog = h("dialog", { class: "sheet nst-sheet" },
    h("div", { class: "sheet-head" }, h("h2", { text: t("nstTitle") }), close),
    h("div", { class: "sheet-body" },
      h("div", { class: "nst-list", role: "radiogroup", "aria-label": t("nstTitle") }, ...rows),
      h("div", { class: "nst-foot" }, go)));

  function pick(i, move) {
    idx = (i + STYLES.length) % STYLES.length;
    const s = STYLES[idx];
    rows.forEach((row, n) => {
      row.setAttribute("aria-checked", String(n === idx));
      row.tabIndex = n === idx ? 0 : -1;
    });
    go.disabled = s.k === here;
    go.textContent = go.disabled ? t("nstHere") : s.k === "now" ? t("nstBack") : t("nstJump");
    if (move) rows[idx].focus();
  }
  rows.forEach((row, n) => row.addEventListener("click", () => pick(n, false)));
  dialog.addEventListener("keydown", (event) => {
    if (event.key === "ArrowUp" || event.key === "ArrowLeft") { event.preventDefault(); pick(idx - 1, true); }
    if (event.key === "ArrowDown" || event.key === "ArrowRight") { event.preventDefault(); pick(idx + 1, true); }
  });

  const shut = (after) => {
    const finish = () => {
      if (dialog.open) dialog.close();
      dialog.remove();
      openDialog = null;
      if (after) after();
    };
    if (REDUCED.matches) return finish();
    dialog.classList.add("closing");
    setTimeout(finish, 190);
  };
  close.addEventListener("click", () => { if (!busy) shut(); });
  dialog.addEventListener("cancel", (event) => {
    event.preventDefault();
    if (!busy) shut();
  });
  dialog.addEventListener("click", (event) => { if (event.target === dialog && !busy) shut(); });

  go.addEventListener("click", () => {
    const target = STYLES[idx];
    if (busy || target.k === here) return;
    const apply = () => {
      setStyle(target.k);
      onChange();
    };
    if (REDUCED.matches) return shut(apply);
    busy = true;
    dialog.classList.add("charge");
    setTimeout(() => shut(() => jump(target, apply)), 620);
  });

  openDialog = dialog;
  document.body.append(dialog);
  if (typeof dialog.showModal === "function") dialog.showModal();
  else dialog.setAttribute("open", "");
  pick(idx, false);
}

/**
 * The jump: stars stretch into lines in the colours of the destination, then a white flash hides
 * the swap and dissolves onto the page in its new look. No text: the page is the arrival.
 */
function jump(style, apply) {
  const canvas = h("canvas");
  const flash = h("div", { class: "nst-flash" });
  const layer = h("div", { class: "nst-warp", "aria-hidden": "true" },
    canvas, flash);
  document.body.append(layer);

  const ctx = canvas.getContext("2d");
  const dpr = Math.min(2, window.devicePixelRatio || 1);
  const W = (canvas.width = Math.round(window.innerWidth * dpr));
  const H = (canvas.height = Math.round(window.innerHeight * dpr));
  const cx = W / 2;
  const cy = H / 2;
  const R = Math.hypot(cx, cy);
  const tint = [...style.tint, "#ffffff", "#bcd4ff"];
  const stars = Array.from({ length: 520 }, (_, i) => ({
    a: Math.random() * Math.PI * 2,
    r: Math.random() * R,
    w: (0.4 + Math.random() * 1.6) * dpr,
    c: tint[i % tint.length],
  }));
  ctx.fillStyle = "#000";
  ctx.fillRect(0, 0, W, H);
  const start = performance.now();
  let swapped = false;

  const frame = (now) => {
    const s = (now - start) / 1000;
    // Slow drift, then a cubic rush until the flash, then a quick settle.
    const v = s < 0.6 ? 0.004
      : s < 2.3 ? 0.004 + ((s - 0.6) / 1.7) ** 3 * 0.17
      : Math.max(0.002, 0.17 * (1 - Math.min(1, (s - 2.3) / 0.9)) ** 3);
    ctx.fillStyle = `rgba(0,0,6,${s < 0.6 ? 1 : 0.26})`;
    ctx.fillRect(0, 0, W, H);
    for (const star of stars) {
      const from = star.r;
      star.r += (star.r + 30 * dpr) * v;
      if (star.r > R) {
        star.r = Math.random() * R * 0.2;
        star.a = Math.random() * Math.PI * 2;
        continue;
      }
      const c = Math.cos(star.a);
      const n = Math.sin(star.a);
      ctx.strokeStyle = v > 0.02 ? star.c : "#fff";
      ctx.lineWidth = star.w * (1 + v * 8);
      ctx.beginPath();
      ctx.moveTo(cx + c * from, cy + n * from);
      ctx.lineTo(cx + c * (star.r + 1), cy + n * (star.r + 1));
      ctx.stroke();
    }
    flash.style.opacity = String(s < 2.05 ? 0 : Math.min(1, (s - 2.05) / 0.25));
    if (s < 2.35) return requestAnimationFrame(frame);
    // Under the white flash the look changes; the flash then dissolves straight onto the page.
    swapped = true;
    apply();
    layer.classList.add("out");
    setTimeout(() => layer.remove(), 720);
  };
  requestAnimationFrame(frame);
  // A hidden tab pauses the animation frames: never leave the page behind the curtain.
  setTimeout(() => {
    if (!swapped) apply();
    layer.remove();
  }, 6000);
}
