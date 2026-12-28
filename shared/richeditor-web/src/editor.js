// The document editor page. The app loads it in its own window (desktop) or a WebView (Android),
// sends { doc, strings, theme } with NoctuEditor.load(), and gets messages back:
// { type: "ready" }, { type: "dirty", value }, { type: "save", doc }, { type: "cancel" }.

import { Editor, Extension } from "@tiptap/core";
import StarterKit from "@tiptap/starter-kit";
import { TableKit } from "@tiptap/extension-table";
import { TextStyle, Color, FontSize } from "@tiptap/extension-text-style";
import TextAlign from "@tiptap/extension-text-align";
import { CellSelection, TableMap } from "@tiptap/pm/tables";
import { Plugin } from "@tiptap/pm/state";
import { toEditor, fromEditor, pxOf } from "./infodoc.js";
import { ICONS } from "./icons.js";

// ---------- bridge ----------

function post(message) {
  const text = JSON.stringify(message);
  if (window.webkit?.messageHandlers?.noctu) window.webkit.messageHandlers.noctu.postMessage(text);
  else if (window.NoctuAndroid) window.NoctuAndroid.postMessage(text);
  else if (window.chrome?.webview) window.chrome.webview.postMessage(text);
  else console.log("[editor]", text);
}

const FR = {
  undo: "Annuler la frappe",
  redo: "Rétablir",
  size: "Taille du texte",
  sizeSmall: "Petit",
  sizeNormal: "Normal",
  sizeLarge: "Grand",
  sizeTitle2: "Sous-titre",
  sizeTitle1: "Titre",
  bold: "Gras",
  italic: "Italique",
  underline: "Souligné",
  strike: "Barré",
  color: "Couleur du texte",
  colorDefault: "Couleur par défaut",
  alignLeft: "Aligner à gauche",
  alignCenter: "Centrer",
  alignRight: "Aligner à droite",
  alignJustify: "Justifier",
  bullets: "Liste à puces",
  numbers: "Liste numérotée",
  link: "Lien",
  linkPrompt: "Adresse du lien",
  linkRemove: "Retirer le lien",
  clear: "Effacer la mise en forme",
  table: "Tableau",
  tableInsert: "Insérer un tableau",
  tableCustom: "Autre taille…",
  rows: "Lignes",
  columns: "Colonnes",
  insert: "Insérer",
  rowAbove: "Insérer une ligne au-dessus",
  rowBelow: "Insérer une ligne en dessous",
  colLeft: "Insérer une colonne à gauche",
  colRight: "Insérer une colonne à droite",
  rowDelete: "Supprimer la ligne",
  colDelete: "Supprimer la colonne",
  headerRow: "Ligne d'en-tête",
  merge: "Fusionner les cellules",
  split: "Annuler la fusion",
  tableDelete: "Supprimer le tableau",
  cut: "Couper",
  copy: "Copier",
  paste: "Coller",
  placeholder: "Écrivez ici…",
  cancel: "Annuler",
  save: "Enregistrer",
  tooLarge: "Le texte est trop long pour être enregistré.",
  leaveText: "Quitter sans enregistrer les modifications ?",
  leave: "Quitter",
  stay: "Continuer",
};

let T = FR;
let editor = null;
let baseline = "";
let maxChars = 400000;

/**
 * Cut, copy and paste from the right-click menu. The macOS window does all three natively. Elsewhere
 * copy and cut work in the page, and paste asks the app, which reads the clipboard and answers with
 * NoctuEditor.pasteHtml() (a page cannot read the clipboard by itself).
 */
function clipboard(name) {
  editor.commands.focus();
  if (window.webkit?.messageHandlers?.noctu) post({ type: "command", name });
  else if (name === "paste" && (window.NoctuAndroid || window.chrome?.webview)) post({ type: "command", name });
  else document.execCommand(name);
}

/** Phones and tablets keep the system's own long-press menu (select, copy, paste). */
const touch = window.matchMedia?.("(pointer: coarse)").matches === true;

// ---------- small DOM helpers ----------

function h(tag, props = {}, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(props)) {
    if (k === "class") node.className = v;
    else if (k.startsWith("on")) node.addEventListener(k.slice(2), v);
    else if (v === true) node.setAttribute(k, "");
    else if (v !== false && v != null) node.setAttribute(k, v);
  }
  for (const child of children.flat()) if (child != null) node.append(child.nodeType ? child : document.createTextNode(child));
  return node;
}

function icon(name) {
  const span = h("span", { class: "ic" });
  span.innerHTML = ICONS[name] || "";
  return span;
}

/** A toolbar button. Mouse down keeps the selection in the text. */
function tool(name, title, run, isOn) {
  const button = h("button", { class: "tool", type: "button", title, "aria-label": title }, icon(name));
  button.addEventListener("mousedown", (e) => e.preventDefault());
  button.addEventListener("click", () => run());
  button._isOn = isOn;
  return button;
}

function sep() {
  return h("span", { class: "sep" });
}

// ---------- popovers and menus ----------

let openPop = null;

function closePop() {
  openPop?.remove();
  openPop = null;
}

function popAt(content, x, y) {
  closePop();
  const pop = h("div", { class: "pop" }, content);
  pop.addEventListener("mousedown", (e) => {
    if (!(e.target instanceof HTMLInputElement)) e.preventDefault();
  });
  document.body.append(pop);
  const r = pop.getBoundingClientRect();
  pop.style.left = `${Math.max(8, Math.min(x, innerWidth - r.width - 8))}px`;
  pop.style.top = `${Math.max(8, Math.min(y, innerHeight - r.height - 8))}px`;
  openPop = pop;
  return pop;
}

function popBelow(anchor, content) {
  const r = anchor.getBoundingClientRect();
  return popAt(content, r.left, r.bottom + 6);
}

document.addEventListener("mousedown", (e) => {
  if (openPop && !openPop.contains(e.target)) closePop();
});
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && openPop) {
    closePop();
    e.stopPropagation();
  }
});

function menuItem(label, run, { disabled = false, checked = null, iconName = null, shortcut = null } = {}) {
  const item = h(
    "button",
    { class: "item", type: "button", disabled },
    h("span", { class: "item-ic" }, checked === true ? icon("check") : iconName ? icon(iconName) : null),
    h("span", { class: "item-label" }, label),
    shortcut ? h("span", { class: "item-key" }, shortcut) : null,
  );
  item.addEventListener("click", () => {
    closePop();
    run();
  });
  return item;
}

// ---------- toolbar ----------

const SIZES = () => [
  [T.sizeSmall, 13],
  [T.sizeNormal, 16],
  [T.sizeLarge, 19],
  [T.sizeTitle2, 22],
  [T.sizeTitle1, 28],
];

const COLORS = [
  "#000000", "#434343", "#666666", "#999999", "#b7b7b7",
  "#c62828", "#ef6c00", "#f9a825", "#2e7d32", "#00838f",
  "#1565c0", "#283593", "#6a1b9a", "#ad1457", "#4e342e",
];

function currentSize() {
  return pxOf(editor.getAttributes("textStyle").fontSize) || 16;
}

function sizeLabel(px) {
  const named = SIZES().find(([, v]) => v === px);
  return named ? named[0] : `${px}`;
}

function buildToolbar(bar) {
  const c = () => editor.chain().focus();
  const sizeButton = h("button", { class: "tool wide", type: "button", title: T.size }, h("span", { class: "size-label" }), icon("expand"));
  sizeButton.addEventListener("mousedown", (e) => e.preventDefault());
  sizeButton.addEventListener("click", () => {
    const now = currentSize();
    popBelow(
      sizeButton,
      h(
        "div",
        { class: "menu" },
        SIZES().map(([label, px]) =>
          menuItem(label, () => (px === 16 ? c().unsetFontSize().run() : c().setFontSize(`${px}px`).run()), { checked: now === px }),
        ),
      ),
    );
  });

  const colorButton = tool("color", T.color, () => {
    const grid = h(
      "div",
      { class: "swatches" },
      COLORS.map((hex) => {
        const sw = h("button", { class: "swatch", type: "button", title: hex });
        sw.style.background = hex;
        sw.addEventListener("click", () => {
          closePop();
          if (hex === "#000000") c().unsetColor().run();
          else c().setColor(hex).run();
        });
        return sw;
      }),
    );
    popBelow(colorButton, h("div", { class: "menu" }, menuItem(T.colorDefault, () => c().unsetColor().run()), grid));
  });

  const linkButton = tool(
    "link",
    T.link,
    () => {
      const current = editor.getAttributes("link").href || "";
      const input = h("input", { class: "field", type: "url", value: current, placeholder: "https://" });
      const apply = () => {
        closePop();
        const url = input.value.trim();
        if (!url) c().extendMarkRange("link").unsetLink().run();
        else c().extendMarkRange("link").setLink({ href: /^(https?:|mailto:|tel:)/i.test(url) ? url : `https://${url}` }).run();
      };
      input.addEventListener("keydown", (e) => {
        if (e.key === "Enter") apply();
      });
      const pop = popBelow(
        linkButton,
        h(
          "div",
          { class: "menu pad" },
          h("label", { class: "label" }, T.linkPrompt),
          input,
          h(
            "div",
            { class: "row" },
            current ? h("button", { class: "btn text", type: "button", onclick: () => { closePop(); c().extendMarkRange("link").unsetLink().run(); } }, T.linkRemove) : null,
            h("button", { class: "btn filled", type: "button", onclick: apply }, "OK"),
          ),
        ),
      );
      setTimeout(() => input.focus(), 0);
      return pop;
    },
    () => editor.isActive("link"),
  );

  const tableButton = tool("table", T.table, () => {
    if (editor.isActive("table")) {
      const r = tableButton.getBoundingClientRect();
      tableMenu(r.left, r.bottom + 6);
    } else tablePicker(tableButton);
  });

  const tools = [
    tool("undo", `${T.undo} (⌘Z)`, () => c().undo().run()),
    tool("redo", `${T.redo} (⇧⌘Z)`, () => c().redo().run()),
    sep(),
    sizeButton,
    sep(),
    tool("bold", `${T.bold} (⌘B)`, () => c().toggleBold().run(), () => editor.isActive("bold")),
    tool("italic", `${T.italic} (⌘I)`, () => c().toggleItalic().run(), () => editor.isActive("italic")),
    tool("underline", `${T.underline} (⌘U)`, () => c().toggleUnderline().run(), () => editor.isActive("underline")),
    tool("strike", T.strike, () => c().toggleStrike().run(), () => editor.isActive("strike")),
    colorButton,
    sep(),
    tool("alignLeft", T.alignLeft, () => c().setTextAlign("left").run(), () => editor.isActive({ textAlign: "left" })),
    tool("alignCenter", T.alignCenter, () => c().setTextAlign("center").run(), () => editor.isActive({ textAlign: "center" })),
    tool("alignRight", T.alignRight, () => c().setTextAlign("right").run(), () => editor.isActive({ textAlign: "right" })),
    tool("alignJustify", T.alignJustify, () => c().setTextAlign("justify").run(), () => editor.isActive({ textAlign: "justify" })),
    sep(),
    tool("bullets", T.bullets, () => c().toggleBulletList().run(), () => editor.isActive("bulletList")),
    tool("numbers", T.numbers, () => c().toggleOrderedList().run(), () => editor.isActive("orderedList")),
    sep(),
    linkButton,
    tableButton,
    sep(),
    tool("clear", T.clear, () => c().unsetAllMarks().setTextAlign("left").run()),
  ];
  bar.append(...tools);

  const refresh = () => {
    for (const t of tools) if (t._isOn) t.classList.toggle("on", !!t._isOn());
    sizeButton.querySelector(".size-label").textContent = sizeLabel(currentSize());
    const color = editor.getAttributes("textStyle").color;
    colorButton.querySelector(".ic").style.setProperty("--bar", color || "currentColor");
    tableButton.classList.toggle("on", editor.isActive("table"));
  };
  editor.on("selectionUpdate", refresh);
  editor.on("transaction", refresh);
  refresh();
}

// ---------- tables ----------

function tablePicker(anchor) {
  const N = 10;
  let rows = 3;
  let cols = 3;
  const caption = h("div", { class: "caption" });
  const cells = [];
  const paint = () => {
    for (const cell of cells) cell.classList.toggle("lit", cell._r <= rows && cell._c <= cols);
    caption.textContent = `${rows} × ${cols}`;
  };
  const grid = h("div", { class: "grid" });
  for (let r = 1; r <= N; r++) {
    for (let c = 1; c <= N; c++) {
      const cell = h("button", { class: "cell", type: "button" });
      cell._r = r;
      cell._c = c;
      cell.addEventListener("mouseenter", () => {
        rows = r;
        cols = c;
        paint();
      });
      cell.addEventListener("click", () => {
        closePop();
        insertTable(r, c);
      });
      cells.push(cell);
      grid.append(cell);
    }
  }
  paint();
  const custom = h("button", { class: "btn text", type: "button" }, T.tableCustom);
  custom.addEventListener("click", () => tableCustom(anchor));
  popBelow(anchor, h("div", { class: "menu pad" }, h("div", { class: "label" }, T.tableInsert), grid, caption, custom));
}

function tableCustom(anchor) {
  const rowsInput = h("input", { class: "field num", type: "number", min: "1", max: "200", value: "4" });
  const colsInput = h("input", { class: "field num", type: "number", min: "1", max: "20", value: "3" });
  const apply = () => {
    const r = Math.min(200, Math.max(1, parseInt(rowsInput.value, 10) || 1));
    const c = Math.min(20, Math.max(1, parseInt(colsInput.value, 10) || 1));
    closePop();
    insertTable(r, c);
  };
  for (const input of [rowsInput, colsInput]) input.addEventListener("keydown", (e) => e.key === "Enter" && apply());
  popBelow(
    anchor,
    h(
      "div",
      { class: "menu pad" },
      h("div", { class: "label" }, T.tableInsert),
      h("div", { class: "row" }, h("label", { class: "pair" }, T.rows, rowsInput), h("label", { class: "pair" }, T.columns, colsInput)),
      h("div", { class: "row end" }, h("button", { class: "btn filled", type: "button", onclick: apply }, T.insert)),
    ),
  );
  setTimeout(() => rowsInput.select(), 0);
}

function insertTable(rows, cols) {
  editor.chain().focus().insertTable({ rows, cols, withHeaderRow: false }).run();
}

function tableMenu(x, y) {
  const c = () => editor.chain().focus();
  const can = editor.can();
  const headerOn = (() => {
    const { $from } = editor.state.selection;
    for (let d = $from.depth; d > 0; d--) {
      const node = $from.node(d);
      if (node.type.name === "table") return node.firstChild?.firstChild?.type.name === "tableHeader";
    }
    return false;
  })();
  popAt(
    h(
      "div",
      { class: "menu" },
      menuItem(T.rowAbove, () => c().addRowBefore().run(), { iconName: "rowAbove" }),
      menuItem(T.rowBelow, () => c().addRowAfter().run(), { iconName: "rowBelow" }),
      menuItem(T.colLeft, () => c().addColumnBefore().run(), { iconName: "colLeft" }),
      menuItem(T.colRight, () => c().addColumnAfter().run(), { iconName: "colRight" }),
      h("div", { class: "divider" }),
      menuItem(T.rowDelete, () => c().deleteRow().run(), { iconName: "rowDelete" }),
      menuItem(T.colDelete, () => c().deleteColumn().run(), { iconName: "colDelete" }),
      h("div", { class: "divider" }),
      menuItem(T.merge, () => c().mergeCells().run(), { disabled: !can.mergeCells(), iconName: "merge" }),
      menuItem(T.split, () => c().splitCell().run(), { disabled: !can.splitCell(), iconName: "split" }),
      menuItem(T.headerRow, () => c().toggleHeaderRow().run(), { checked: headerOn }),
      h("div", { class: "divider" }),
      menuItem(T.tableDelete, () => c().deleteTable().run(), { iconName: "delete" }),
    ),
    x,
    y,
  );
}

/** Right click: cut, copy, paste, and in a table the row, column and cell actions. */
function contextMenu(e) {
  if (touch) return;
  e.preventDefault();
  const inTable = !!e.target.closest?.("td, th");
  if (inTable) {
    // A right click on a cell outside the current selection moves the cursor there first.
    const pos = editor.view.posAtCoords({ left: e.clientX, top: e.clientY });
    const sel = editor.state.selection;
    if (pos && !(sel instanceof CellSelection) && (pos.pos < sel.from || pos.pos > sel.to)) {
      editor.chain().focus().setTextSelection(pos.pos).run();
    }
    tableMenu(e.clientX, e.clientY);
    return;
  }
  const empty = editor.state.selection.empty;
  popAt(
    h(
      "div",
      { class: "menu" },
      menuItem(T.cut, () => clipboard("cut"), { disabled: empty, shortcut: "⌘X" }),
      menuItem(T.copy, () => clipboard("copy"), { disabled: empty, shortcut: "⌘C" }),
      menuItem(T.paste, () => clipboard("paste"), { shortcut: "⌘V" }),
      h("div", { class: "divider" }),
      menuItem(T.clear, () => editor.chain().focus().unsetAllMarks().run(), { iconName: "clear" }),
    ),
    e.clientX,
    e.clientY,
  );
}

// ---------- save / cancel ----------

function snapshot() {
  return JSON.stringify(fromEditor(editor.getJSON()));
}

function dirty() {
  return snapshot() !== baseline;
}

function confirmLeave() {
  const veil = h("div", { class: "veil" });
  const box = h(
    "div",
    { class: "dialog" },
    h("p", {}, T.leaveText),
    h(
      "div",
      { class: "row end" },
      h("button", { class: "btn text", type: "button", onclick: () => veil.remove() }, T.stay),
      h("button", { class: "btn filled", type: "button", onclick: () => post({ type: "cancel" }) }, T.leave),
    ),
  );
  veil.append(box);
  document.body.append(veil);
}

function cancel() {
  if (dirty()) confirmLeave();
  else post({ type: "cancel" });
}

function save() {
  const doc = fromEditor(editor.getJSON());
  const text = JSON.stringify(doc);
  const error = document.getElementById("error");
  if (text.length > maxChars) {
    error.textContent = T.tooLarge;
    return;
  }
  error.textContent = "";
  baseline = text;
  post({ type: "save", doc: text });
}

// ---------- start ----------

/** ⌘S / Ctrl+S saves. Tab between cells comes with the table extension. */
const Keys = Extension.create({
  name: "noctuKeys",
  addKeyboardShortcuts() {
    return {
      "Mod-s": () => {
        save();
        return true;
      },
    };
  },
});


/**
 * Keeps every table inside the page, like Google Docs: when a column is added (or a pasted table
 * is too wide) the columns shrink in proportion. A narrower table is left as the user sized it.
 */
const FitTables = Extension.create({
  name: "noctuFitTables",
  addProseMirrorPlugins() {
    const view = () => this.editor.view;
    return [
      new Plugin({
        appendTransaction(transactions, _old, state) {
          if (!transactions.some((t) => t.docChanged)) return null;
          let available = 700;
          try {
            available = Math.max(240, view().dom.clientWidth - 2);
          } catch (_) {}
          let tr = null;
          state.doc.descendants((node, pos) => {
            if (node.type.name !== "table") return true;
            const map = TableMap.get(node);
            const widths = Array(map.width).fill(0);
            const seen = new Set();
            for (let i = 0; i < map.map.length; i++) {
              const at = map.map[i];
              if (seen.has(at)) continue;
              seen.add(at);
              const cell = node.nodeAt(at);
              const col = i % map.width;
              const span = cell.attrs.colspan || 1;
              for (let k = 0; k < span; k++) {
                const w = cell.attrs.colwidth?.[k];
                if (w && !widths[col + k]) widths[col + k] = w;
              }
            }
            const known = widths.filter((w) => w > 0);
            const fallback = known.length ? known.reduce((a, b) => a + b, 0) / known.length : available / map.width;
            const full = widths.map((w) => w || fallback);
            const total = full.reduce((a, b) => a + b, 0);
            const missing = widths.some((w) => !w);
            if (total <= available + 1 && !missing) return false;
            const scale = Math.min(1, available / total);
            const target = full.map((w) => Math.max(60, Math.floor(w * scale)));
            seen.clear();
            for (let i = 0; i < map.map.length; i++) {
              const at = map.map[i];
              if (seen.has(at)) continue;
              seen.add(at);
              const cell = node.nodeAt(at);
              const col = i % map.width;
              const span = cell.attrs.colspan || 1;
              const colwidth = target.slice(col, col + span);
              tr = (tr || state.tr).setNodeMarkup(pos + 1 + at, null, { ...cell.attrs, colwidth });
            }
            return false;
          });
          return tr;
        },
      }),
    ];
  },
});

function applyTheme(theme = {}) {
  const root = document.documentElement.style;
  for (const [k, v] of Object.entries(theme)) if (typeof v === "string") root.setProperty(`--${k}`, v);
  document.documentElement.dataset.dark = theme.dark === "true" ? "true" : "false";
}

function start({ doc, strings, theme, maxJsonChars } = {}) {
  T = { ...FR, ...(strings || {}) };
  if (maxJsonChars) maxChars = maxJsonChars;
  applyTheme(theme);
  const app = document.getElementById("app");
  app.replaceChildren();
  const bar = h("div", { class: "toolbar", role: "toolbar" });
  const page = h("div", { class: "page" });
  const scroller = h("div", { class: "scroller" }, page);
  const footer = h(
    "div",
    { class: "footer" },
    h("span", { id: "error", class: "error" }),
    h("button", { class: "btn text", type: "button", onclick: cancel }, T.cancel),
    h("button", { class: "btn filled", type: "button", onclick: save }, T.save),
  );
  app.append(bar, scroller, footer);

  editor?.destroy();
  editor = new Editor({
    element: page,
    extensions: [
      StarterKit.configure({ link: { openOnClick: false, autolink: true, defaultProtocol: "https" }, code: false, codeBlock: false }),
      TextStyle,
      Color,
      FontSize,
      TextAlign.configure({ types: ["heading", "paragraph"] }),
      TableKit.configure({ table: { resizable: true, cellMinWidth: 60, lastColumnResizable: true } }),
      Keys,
      FitTables,
    ],
    content: toEditor(doc ? JSON.parse(doc) : null),
    editorProps: { attributes: { class: "doc", spellcheck: "true" } },
    autofocus: "start",
  });
  baseline = snapshot();
  let wasDirty = false;
  editor.on("update", () => {
    const now = dirty();
    if (now !== wasDirty) {
      wasDirty = now;
      post({ type: "dirty", value: now });
    }
  });
  page.addEventListener("contextmenu", contextMenu);
  page.addEventListener("click", (e) => {
    if (e.target === page) editor.commands.focus("end");
  });
  buildToolbar(bar);
}

window.NoctuEditor = {
  load: (payload) => start(typeof payload === "string" ? JSON.parse(payload) : payload),
  /** Clipboard content read by the app, pasted as if typed ⌘V: same cleaning, same formatting. */
  pasteHtml: (html, text) => {
    if (!editor) return;
    editor.commands.focus();
    if (html) editor.view.pasteHTML(html);
    else if (text) editor.view.pasteText(text);
  },
  /** The window's close button: same check as Cancel. */
  requestClose: () => cancel(),
  isDirty: () => (editor ? dirty() : false),
};

document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && !openPop && !document.querySelector(".veil")) cancel();
});

post({ type: "ready" });
