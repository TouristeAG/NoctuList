// InfoDoc (the JSON the app stores and NoctuSpace reads) <-> the editor's ProseMirror JSON.
// InfoDoc knows paragraphs (align, bullet or numbered list, styled runs) and tables (header row,
// relative column widths, cells of paragraphs). Anything else the editor holds (headings, quotes,
// nested lists, pasted oddities) is folded into that on save.

const BODY_PX = 16;
const ALIGN_TO = { L: "left", C: "center", R: "right", J: "justify" };
const ALIGN_FROM = { left: "L", center: "C", right: "R", justify: "J" };
/** Heading levels the editor may hold (pasted titles) and the size they keep once saved. */
const HEADING_PX = { 1: 28, 2: 22, 3: 19, 4: 17, 5: 16, 6: 16 };
/** Default column width (px) when a saved table is opened. */
const TABLE_PX = 700;

// ---------- InfoDoc -> editor ----------

function marksOf(run) {
  const marks = [];
  if (run.b) marks.push({ type: "bold" });
  if (run.i) marks.push({ type: "italic" });
  if (run.u) marks.push({ type: "underline" });
  if (run.s) marks.push({ type: "strike" });
  if (run.link) marks.push({ type: "link", attrs: { href: run.link } });
  const style = {};
  if (run.color) style.color = run.color;
  if (run.size && run.size !== BODY_PX) style.fontSize = `${run.size}px`;
  if (Object.keys(style).length) marks.push({ type: "textStyle", attrs: style });
  return marks;
}

function inlineOf(runs) {
  const out = [];
  for (const run of runs || []) {
    const parts = String(run.text || "").split("\n");
    parts.forEach((part, i) => {
      if (i > 0) out.push({ type: "hardBreak" });
      if (part) {
        const node = { type: "text", text: part };
        const marks = marksOf(run);
        if (marks.length) node.marks = marks;
        out.push(node);
      }
    });
  }
  return out;
}

function paragraphOf(block) {
  const node = { type: "paragraph" };
  if (block.align && block.align !== "L") node.attrs = { textAlign: ALIGN_TO[block.align] };
  const content = inlineOf(block.runs);
  if (content.length) node.content = content;
  return node;
}

function tableOf(block) {
  const rows = block.rows || [];
  const cols = Math.max(1, ...rows.map((r) => r.length));
  const widths = block.widths && block.widths.length === cols ? block.widths : Array(cols).fill(1);
  const total = widths.reduce((a, b) => a + b, 0) || cols;
  const px = widths.map((w) => Math.max(60, Math.round((w / total) * TABLE_PX)));
  return {
    type: "table",
    content: rows.map((row, r) => ({
      type: "tableRow",
      content: Array.from({ length: cols }, (_, c) => {
        const cell = row[c] || { paras: [] };
        const paras = (cell.paras || []).map(paragraphOf);
        return {
          type: r === 0 && block.header ? "tableHeader" : "tableCell",
          attrs: { colwidth: [px[c]] },
          content: paras.length ? paras : [{ type: "paragraph" }],
        };
      }),
    })),
  };
}

export function toEditor(doc) {
  const blocks = (doc && doc.blocks) || [];
  const content = [];
  let list = null;
  for (const block of blocks) {
    if (block.t === "table") {
      list = null;
      content.push(tableOf(block));
      continue;
    }
    const kind = block.list === "BULLET" ? "bulletList" : block.list === "NUMBER" ? "orderedList" : null;
    if (!kind) {
      list = null;
      content.push(paragraphOf(block));
      continue;
    }
    if (!list || list.type !== kind) {
      list = { type: kind, content: [] };
      content.push(list);
    }
    list.content.push({ type: "listItem", content: [paragraphOf(block)] });
  }
  if (!content.length) content.push({ type: "paragraph" });
  return { type: "doc", content };
}

// ---------- editor -> InfoDoc ----------

/** "11pt", "14.6667px", "1.2em" -> whole px, or null. */
export function pxOf(value) {
  if (value == null) return null;
  const m = String(value).trim().match(/^([\d.]+)\s*(px|pt|em|rem)?$/i);
  if (!m) return null;
  const n = parseFloat(m[1]);
  const unit = (m[2] || "px").toLowerCase();
  const px = unit === "pt" ? (n * 4) / 3 : unit === "px" ? n : n * BODY_PX;
  if (!isFinite(px) || px <= 0) return null;
  return Math.min(72, Math.max(8, Math.round(px)));
}

/** "#abc", "rgb(1, 2, 3)" -> "#rrggbb", or null. Black text is the default, so it is dropped. */
export function hexOf(value) {
  if (!value) return null;
  let v = String(value).trim().toLowerCase();
  const rgb = v.match(/^rgba?\(\s*(\d+)[ ,]+(\d+)[ ,]+(\d+)/);
  if (rgb) v = `#${[rgb[1], rgb[2], rgb[3]].map((c) => Math.min(255, +c).toString(16).padStart(2, "0")).join("")}`;
  if (/^#[0-9a-f]{3}$/.test(v)) v = `#${[...v.slice(1)].map((c) => c + c).join("")}`;
  if (!/^#[0-9a-f]{6}$/.test(v)) return null;
  return v === "#000000" ? null : v;
}

const SAFE_LINK = /^(https?:\/\/[^\s<>"]+|mailto:[^\s<>"]+|tel:[0-9+() .-]+)$/i;

function runsOf(nodes, base = {}) {
  const runs = [];
  for (const node of nodes || []) {
    if (node.type === "hardBreak") {
      runs.push({ ...base, text: "\n" });
      continue;
    }
    if (node.type !== "text") continue;
    const run = { ...base, text: node.text };
    for (const mark of node.marks || []) {
      if (mark.type === "bold") run.b = true;
      else if (mark.type === "italic") run.i = true;
      else if (mark.type === "underline") run.u = true;
      else if (mark.type === "strike") run.s = true;
      else if (mark.type === "link") {
        const href = String(mark.attrs?.href || "").trim();
        if (SAFE_LINK.test(href)) run.link = href;
      } else if (mark.type === "textStyle") {
        const color = hexOf(mark.attrs?.color);
        const size = pxOf(mark.attrs?.fontSize);
        if (color) run.color = color;
        if (size && size !== BODY_PX) run.size = size;
      }
    }
    runs.push(run);
  }
  return runs;
}

function alignOf(node) {
  return ALIGN_FROM[node.attrs?.textAlign] || "L";
}

function paraBlock(node, list = "NONE", base = {}) {
  const block = { t: "p", runs: runsOf(node.content, base) };
  const align = alignOf(node);
  if (align !== "L") block.align = align;
  if (list !== "NONE") block.list = list;
  return block;
}

/** Paragraphs of any block node: headings become bold, larger text; lists are flattened. */
function paragraphsOf(node, list = "NONE") {
  switch (node.type) {
    case "paragraph":
      return [paraBlock(node, list)];
    case "heading": {
      const size = HEADING_PX[node.attrs?.level] || BODY_PX;
      return [paraBlock(node, list, size !== BODY_PX ? { b: true, size } : { b: true })];
    }
    case "bulletList":
    case "orderedList": {
      const kind = node.type === "bulletList" ? "BULLET" : "NUMBER";
      return (node.content || []).flatMap((item) => (item.content || []).flatMap((child) => paragraphsOf(child, kind)));
    }
    case "listItem":
      return (node.content || []).flatMap((child) => paragraphsOf(child, list));
    case "blockquote":
      return (node.content || []).flatMap((child) => paragraphsOf(child, list));
    case "codeBlock":
      return [{ t: "p", runs: runsOf(node.content) }];
    case "table":
      // A table inside a cell: its cells' text, one paragraph each.
      return (node.content || []).flatMap((row) => (row.content || []).flatMap((cell) => (cell.content || []).flatMap((c) => paragraphsOf(c))));
    default:
      return [];
  }
}

function tableBlock(node) {
  const rows = (node.content || []).filter((r) => r.type === "tableRow");
  const header = rows.length > 1 && (rows[0].content || []).every((c) => c.type === "tableHeader");
  let widths = [];
  const out = rows.map((row) =>
    (row.content || []).flatMap((cell) => {
      const span = Math.max(1, cell.attrs?.colspan || 1);
      const paras = (cell.content || []).flatMap((c) => paragraphsOf(c));
      // Merged cells are not stored yet: the text stays in the first one, the others are empty.
      return [{ paras }, ...Array.from({ length: span - 1 }, () => ({ paras: [] }))];
    }),
  );
  const cols = Math.max(1, ...out.map((r) => r.length));
  for (const row of out) while (row.length < cols) row.push({ paras: [] });
  const first = rows[0]?.content || [];
  const px = first.flatMap((cell) => {
    const span = Math.max(1, cell.attrs?.colspan || 1);
    const w = cell.attrs?.colwidth || [];
    return Array.from({ length: span }, (_, i) => w[i] || 0);
  });
  if (px.length === cols && px.some((w) => w > 0)) {
    const known = px.filter((w) => w > 0);
    const fill = known.reduce((a, b) => a + b, 0) / known.length;
    const all = px.map((w) => w || fill);
    const total = all.reduce((a, b) => a + b, 0);
    widths = all.map((w) => Math.round((w / total) * 1000) / 1000);
  }
  const block = { t: "table", rows: out };
  if (header) block.header = true;
  if (widths.length) block.widths = widths;
  return block;
}

export function fromEditor(json) {
  const blocks = [];
  for (const node of json?.content || []) {
    if (node.type === "table") blocks.push(tableBlock(node));
    else if (node.type !== "horizontalRule") blocks.push(...paragraphsOf(node));
  }
  return { v: 1, blocks };
}
