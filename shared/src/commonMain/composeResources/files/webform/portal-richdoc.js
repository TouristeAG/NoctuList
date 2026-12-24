// Volunteer benefits text: turns the published document (InfoDoc JSON written by the app) into a
// plain tree of { tag, attrs, style, children } and { text } nodes. No DOM and no Firebase here, so
// it can be unit tested in Node; the portal builds the elements with el() and sets each style
// through the CSSOM (the site's CSP refuses style attributes).

const MAX_BLOCKS = 2000;
const MAX_RUNS = 2000;
const MAX_ROWS = 200;
const MAX_COLS = 20;
const BODY_PX = 16;
const SAFE_LINK = /^(https?:\/\/[^\s<>"]+|mailto:[^\s<>"]+|tel:[0-9+() .-]+)$/i;
const ALIGN = { C: "center", R: "right", J: "justify" };

const list = (value, max) => (Array.isArray(value) ? value.slice(0, max) : []);
const isObject = (value) => value !== null && typeof value === "object" && !Array.isArray(value);

/** Same rule as the app's InfoLinks: web, mail and phone links only. */
export function safeLink(url) {
  if (typeof url !== "string") return null;
  const value = url.trim();
  return value.length <= 2000 && SAFE_LINK.test(value) ? value : null;
}

function rgbOf(hex) {
  if (typeof hex !== "string") return null;
  let value = hex.trim().toLowerCase();
  if (/^#[0-9a-f]{3}$/.test(value)) value = `#${[...value.slice(1)].map((c) => c + c).join("")}`;
  if (!/^#[0-9a-f]{6}$/.test(value)) return null;
  return [1, 3, 5].map((i) => parseInt(value.slice(i, i + 2), 16));
}

const hexOf = (rgb) => `#${rgb.map((c) => Math.round(Math.min(255, Math.max(0, c))).toString(16).padStart(2, "0")).join("")}`;

function luminance(rgb) {
  const [r, g, b] = rgb.map((c) => {
    const s = c / 255;
    return s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

/** WCAG contrast ratio of two colours (1 to 21), 0 when one is not a colour. */
export function contrast(a, b) {
  const x = rgbOf(a);
  const y = rgbOf(b);
  if (!x || !y) return 0;
  const [hi, lo] = [luminance(x), luminance(y)].sort((m, n) => n - m);
  return (hi + 0.05) / (lo + 0.05);
}

function toHsl([r, g, b]) {
  const [rr, gg, bb] = [r / 255, g / 255, b / 255];
  const max = Math.max(rr, gg, bb);
  const min = Math.min(rr, gg, bb);
  const l = (max + min) / 2;
  if (max === min) return [0, 0, l];
  const d = max - min;
  const s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
  const h = max === rr ? (gg - bb) / d + (gg < bb ? 6 : 0) : max === gg ? (bb - rr) / d + 2 : (rr - gg) / d + 4;
  return [h / 6, s, l];
}

function toRgb([h, s, l]) {
  if (s === 0) return [l * 255, l * 255, l * 255];
  const q = l < 0.5 ? l * (1 + s) : l + s - l * s;
  const p = 2 * l - q;
  const channel = (t) => {
    const u = t < 0 ? t + 1 : t > 1 ? t - 1 : t;
    if (u < 1 / 6) return p + (q - p) * 6 * u;
    if (u < 1 / 2) return q;
    if (u < 2 / 3) return p + (q - p) * (2 / 3 - u) * 6;
    return p;
  };
  return [channel(h + 1 / 3), channel(h), channel(h - 1 / 3)].map((c) => c * 255);
}

/**
 * A colour that stays readable on the page: same hue, lightness raised (dark theme, against
 * #111) or lowered (light theme, against #fff) until the contrast reaches 4.5. Null when [hex] is
 * not a colour.
 */
export function readableColor(hex, dark) {
  const rgb = rgbOf(hex);
  if (!rgb) return null;
  const background = dark ? "#111111" : "#ffffff";
  let color = hexOf(rgb);
  if (contrast(color, background) >= 4.5) return color;
  const [h, s, start] = toHsl(rgb);
  for (let step = 1; step <= 50; step++) {
    const l = Math.min(1, Math.max(0, start + (dark ? 0.02 : -0.02) * step));
    color = hexOf(toRgb([h, s, l]));
    if (contrast(color, background) >= 4.5) return color;
  }
  return dark ? "#ffffff" : "#000000";
}

/**
 * Whether the page behind a text is dark, from the text's computed colour ("rgb(r, g, b)"): light
 * text means a dark page. The NoctuSpace-Temps looks keep their own palette whatever the theme,
 * so the theme setting alone cannot tell. Null when the colour cannot be read.
 */
export function darkBehind(cssColor) {
  const m = /^rgba?\(\s*(\d+)[\s,]+(\d+)[\s,]+(\d+)/i.exec(String(cssColor || "").trim());
  if (!m) return null;
  return luminance([Number(m[1]), Number(m[2]), Number(m[3])]) > 0.4;
}

function textOf(value) {
  return typeof value === "string" ? value : "";
}

function sizeOf(run) {
  const n = Number(run.size);
  return Number.isFinite(n) && n > 0 ? Math.min(72, Math.max(8, Math.round(n))) : BODY_PX;
}

const rem = (px) => `${Math.round((px / BODY_PX) * 1000) / 1000}rem`;

/** One run: text, wrapped in em, strong and a link as it needs, the style on the outer element. */
function runNode(run, { dark, heading }) {
  let node = { text: textOf(run.text) };
  const style = {};
  const size = sizeOf(run);
  if (!heading && size !== BODY_PX) style.fontSize = rem(size);
  const color = readableColor(run.color, dark);
  if (color) style.color = color;
  const lines = [run.u === true ? "underline" : "", run.s === true ? "line-through" : ""].filter(Boolean);
  if (lines.length) style.textDecoration = lines.join(" ");
  if (run.i === true) node = { tag: "em", attrs: {}, children: [node] };
  if (run.b === true && !heading) node = { tag: "strong", attrs: {}, children: [node] };
  const href = safeLink(run.link);
  if (href) node = { tag: "a", attrs: { href, target: "_blank", rel: "noopener" }, children: [node] };
  if (Object.keys(style).length) {
    if (node.tag) node.style = style;
    else node = { tag: "span", attrs: {}, style, children: [node] };
  }
  return node;
}

function runsOf(block) {
  return list(block.runs, MAX_RUNS).filter(isObject).filter((r) => textOf(r.text).length > 0);
}

/** Paragraph whose text is all bold and at least 20 px: a heading (24 and up: h3, else h4). */
function headingTag(runs) {
  const visible = runs.filter((r) => textOf(r.text).trim().length > 0);
  if (!visible.length || !visible.every((r) => r.b === true)) return null;
  const smallest = Math.min(...visible.map(sizeOf));
  if (smallest >= 24) return "h3";
  if (smallest >= 20) return "h4";
  return null;
}

function alignStyle(block) {
  const align = ALIGN[block.align];
  return align ? { textAlign: align } : null;
}

function withStyle(node, style) {
  if (style) node.style = style;
  return node;
}

function paragraphNode(block, opts, tag = "p") {
  const runs = runsOf(block);
  const heading = tag === "p" ? headingTag(runs) : null;
  const children = runs.length ? runs.map((r) => runNode(r, { ...opts, heading: Boolean(heading) })) : [{ tag: "br", attrs: {} }];
  return withStyle({ tag: heading || tag, attrs: {}, children }, alignStyle(block));
}

function cellNode(cell, tag, opts) {
  const paras = isObject(cell) ? list(cell.paras, MAX_BLOCKS).filter(isObject).filter((p) => p.t !== "table") : [];
  return { tag, attrs: {}, children: blocksOf(paras, opts) };
}

function tableNode(block, opts) {
  const rows = list(block.rows, MAX_ROWS).filter(Array.isArray).map((row) => row.slice(0, MAX_COLS));
  if (!rows.length) return null;
  const columns = Math.max(...rows.map((r) => r.length));
  if (!columns) return null;
  const children = [];
  const widths = list(block.widths, MAX_COLS).map(Number);
  if (widths.length === columns && widths.every((w) => Number.isFinite(w) && w > 0)) {
    const total = widths.reduce((a, b) => a + b, 0);
    children.push({
      tag: "colgroup",
      attrs: {},
      children: widths.map((w) => ({ tag: "col", attrs: {}, style: { width: `${Math.round((w / total) * 1000) / 10}%` } })),
    });
  }
  const line = (row, tag) => ({
    tag: "tr",
    attrs: {},
    children: Array.from({ length: columns }, (_, i) => cellNode(row[i], tag, opts)),
  });
  const header = block.header === true;
  if (header) children.push({ tag: "thead", attrs: {}, children: [line(rows[0], "th")] });
  const body = (header ? rows.slice(1) : rows).map((row) => line(row, "td"));
  if (body.length) children.push({ tag: "tbody", attrs: {}, children: body });
  return {
    tag: "div",
    attrs: { class: "richdoc-scroll" },
    children: [{ tag: "table", attrs: { class: "richdoc-table" }, children }],
  };
}

function blocksOf(blocks, opts) {
  const out = [];
  let open = null;
  for (const block of blocks) {
    if (block.t === "table") {
      open = null;
      const table = tableNode(block, opts);
      if (table) out.push(table);
      continue;
    }
    const kind = block.list === "BULLET" ? "ul" : block.list === "NUMBER" ? "ol" : null;
    if (!kind) {
      open = null;
      out.push(paragraphNode(block, opts));
      continue;
    }
    if (!open || open.tag !== kind) {
      open = { tag: kind, attrs: {}, children: [] };
      out.push(open);
    }
    open.children.push(paragraphNode(block, opts, "li"));
  }
  return out;
}

/** The tree of a published benefits document; empty for anything that is not one. */
export function richDocTree(doc, { dark = false } = {}) {
  if (!isObject(doc)) return [];
  const blocks = list(doc.blocks, MAX_BLOCKS).filter(isObject);
  // The app trims blank lines at both ends before publishing.
  return blocksOf(blocks, { dark: dark === true });
}
