import { test } from "node:test";
import assert from "node:assert/strict";

const { richDocTree, readableColor, contrast, darkBehind } = await import("../site/portal-richdoc.js");

const run = (text, extra = {}) => ({ text, ...extra });
const para = (runs, extra = {}) => ({ t: "p", runs, ...extra });

/** All nodes of a tree, depth first. */
function nodes(tree) {
  const out = [];
  const walk = (n) => {
    out.push(n);
    (n.children || []).forEach(walk);
  };
  tree.forEach(walk);
  return out;
}
const textOf = (n) => (n.text ?? "") + (n.children || []).map(textOf).join("");

test("paragraphsListsAndHeadings", () => {
  const tree = richDocTree({
    v: 1,
    blocks: [
      para([run("Nos avantages", { b: true, size: 28 })]),
      para([run("Sous-titre", { b: true, size: 20 })]),
      para([run("Un texte "), run("gras", { b: true }), run(" et "), run("petit", { size: 12, i: true })], { align: "C" }),
      para([run("Entrée")], { list: "BULLET" }),
      para([run("Boisson")], { list: "BULLET" }),
      para([run("Un")], { list: "NUMBER" }),
      para([]),
    ],
  });
  assert.deepEqual(tree.map((n) => n.tag), ["h3", "h4", "p", "ul", "ol", "p"]);
  assert.equal(textOf(tree[0]), "Nos avantages");
  assert.deepEqual(tree[2].style, { textAlign: "center" });
  assert.ok(nodes(tree).every((n) => !n.attrs || !("style" in n.attrs)), "the CSP refuses style attributes");
  const strong = nodes([tree[2]]).find((n) => n.tag === "strong");
  assert.equal(textOf(strong), "gras");
  const small = nodes([tree[2]]).find((n) => n.tag === "em");
  assert.equal(small.style.fontSize, "0.75rem");
  assert.deepEqual(tree[3].children.map((n) => [n.tag, textOf(n)]), [["li", "Entrée"], ["li", "Boisson"]]);
  assert.equal(tree[5].children[0].tag, "br");
});

test("tableInScrollWrapper", () => {
  const cell = (text) => ({ paras: [para([run(text)])] });
  const [wrap] = richDocTree({
    v: 1,
    blocks: [{ t: "table", header: true, widths: [0.25, 0.75], rows: [[cell("Quoi"), cell("Combien")], [cell("Entrée"), cell("Gratuite")]] }],
  });
  assert.equal(wrap.tag, "div");
  assert.equal(wrap.attrs.class, "richdoc-scroll");
  const table = wrap.children[0];
  assert.equal(table.tag, "table");
  assert.equal(table.attrs.class, "richdoc-table");
  const all = nodes([table]);
  assert.deepEqual(all.filter((n) => n.tag === "col").map((n) => n.style.width), ["25%", "75%"]);
  assert.deepEqual(all.filter((n) => n.tag === "th").map(textOf), ["Quoi", "Combien"]);
  assert.deepEqual(all.filter((n) => n.tag === "td").map(textOf), ["Entrée", "Gratuite"]);
});

test("unsafeLinkNeverRendered", () => {
  const [p] = richDocTree({
    v: 1,
    blocks: [para([run("clic", { link: "javascript:alert(1)" }), run(" site", { link: "https://noctua.ch" }), run(" mail", { link: "mailto:a@b.ch" })])],
  });
  const links = nodes([p]).filter((n) => n.tag === "a");
  assert.deepEqual(links.map((a) => a.attrs.href), ["https://noctua.ch", "mailto:a@b.ch"]);
  assert.ok(links.every((a) => a.attrs.target === "_blank" && a.attrs.rel === "noopener"));
  assert.ok(JSON.stringify(p).indexOf("javascript") < 0);
  assert.equal(textOf(p), "clic site mail");
});

test("darkModeLightensDarkColors", () => {
  const dark = readableColor("#1a237e", true);
  assert.ok(contrast(dark, "#111111") >= 4.5, dark);
  const light = readableColor("#ffeb3b", false);
  assert.ok(contrast(light, "#ffffff") >= 4.5, light);
  assert.equal(readableColor("#d33d1b", false), "#d33d1b");
  assert.equal(readableColor("nope", true), null);
  const [p] = richDocTree({ v: 1, blocks: [para([run("bleu", { color: "#1a237e" })])] }, { dark: true });
  const span = nodes([p]).find((n) => n.style?.color);
  assert.equal(span.style.color, readableColor("#1a237e", true));
});

test("garbageDocGivesEmptyTree", () => {
  for (const doc of [null, undefined, 3, "x", {}, { blocks: "x" }, { blocks: [null, 4, { t: "p", runs: "x" }] }, { blocks: [{ t: "table", rows: [null, [4]] }] }]) {
    const tree = richDocTree(doc);
    assert.ok(Array.isArray(tree));
    assert.ok(nodes(tree).every((n) => typeof n.tag === "string" || typeof n.text === "string"));
  }
  assert.deepEqual(richDocTree(null), []);
});

test("darkPageFromTextColor", () => {
  // The looks keep their own palette whatever the theme: the text colour tells the background.
  assert.equal(darkBehind("rgb(243, 241, 236)"), true);
  assert.equal(darkBehind("rgb(255, 255, 255)"), true);
  assert.equal(darkBehind("rgb(17, 17, 17)"), false);
  assert.equal(darkBehind("rgba(27, 26, 23, 0.9)"), false);
  assert.equal(darkBehind(""), null);
  assert.equal(darkBehind("currentcolor"), null);
});
