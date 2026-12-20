// The site's own drop-down: every <select> on the page keeps working as before (value, "change"
// event, options rebuilt by the page), but what people see and use is a button and a list drawn
// by the site, so both follow the active look and can be animated. Loaded by each page as a
// module; it finds the selects by itself, including the ones a page adds later.

const REDUCED = window.matchMedia("(prefers-reduced-motion: reduce)");
const done = new WeakSet();
let openMenu = null;

function closeOpen(focusButton) {
  if (!openMenu) return;
  const { menu, button } = openMenu;
  openMenu = null;
  button.setAttribute("aria-expanded", "false");
  const remove = () => menu.remove();
  if (REDUCED.matches) remove();
  else {
    menu.classList.add("closing");
    setTimeout(remove, 140);
  }
  if (focusButton) button.focus();
}

function enhance(select) {
  if (done.has(select) || select.multiple) return;
  done.add(select);

  const label = document.createElement("span");
  label.className = "ns-select-label";
  const button = document.createElement("button");
  button.type = "button";
  // The look's rules for .lang-select and .field apply to the button as they did to the select.
  button.className = `ns-select ${select.className}`.trim();
  button.setAttribute("aria-haspopup", "listbox");
  button.setAttribute("aria-expanded", "false");
  button.append(label);
  select.classList.add("ns-native");
  select.tabIndex = -1;
  select.setAttribute("aria-hidden", "true");
  select.after(button);

  const current = () => select.options[select.selectedIndex] || null;
  const paint = () => {
    const option = current();
    label.textContent = option ? option.textContent : "";
    button.classList.toggle("empty", !option || option.value === "");
    button.disabled = select.disabled;
    const name = select.getAttribute("aria-label") || select.labels?.[0]?.textContent?.trim();
    if (name) button.setAttribute("aria-label", `${name}: ${label.textContent}`);
  };

  // Pages set select.value from script, which fires no event: repaint the button then too.
  const proto = Object.getOwnPropertyDescriptor(HTMLSelectElement.prototype, "value");
  Object.defineProperty(select, "value", {
    configurable: true,
    get() { return proto.get.call(this); },
    set(next) { proto.set.call(this, next); paint(); },
  });
  select.addEventListener("change", paint);
  // Options are rebuilt when the language changes.
  new MutationObserver(paint).observe(select, { childList: true, subtree: true, characterData: true, attributes: true, attributeFilter: ["disabled"] });
  // A click on the field's <label> lands on the hidden select: hand it to the button.
  select.addEventListener("focus", () => button.focus());

  function choose(option) {
    const changed = select.value !== option.value;
    select.value = option.value;
    closeOpen(true);
    if (changed) select.dispatchEvent(new Event("change", { bubbles: true }));
  }

  function open() {
    if (openMenu) closeOpen(false);
    const menu = document.createElement("div");
    menu.className = `ns-menu${select.classList.contains("lang-select") ? " lang" : ""}`;
    menu.setAttribute("role", "listbox");
    menu.tabIndex = -1;
    const items = [...select.options].filter((o) => !o.disabled).map((option) => {
      const item = document.createElement("div");
      item.className = "ns-option";
      item.setAttribute("role", "option");
      item.setAttribute("aria-selected", String(option.selected));
      if (option.lang) item.lang = option.lang;
      // data-name: a longer name for the list than the short one on the button ("Français" for "FR").
      item.textContent = option.dataset.name || option.textContent;
      if (option.value === "") item.classList.add("placeholder");
      item.addEventListener("click", () => choose(option));
      item.addEventListener("pointermove", () => mark(items.indexOf(item)));
      item._option = option;
      return item;
    });
    menu.append(...items);
    let active = Math.max(0, items.findIndex((i) => i._option.selected));
    function mark(i) {
      active = (i + items.length) % items.length;
      items.forEach((item, n) => item.classList.toggle("active", n === active));
      items[active].scrollIntoView({ block: "nearest" });
    }

    // Inside an open window the list must live in that window, or it would sit underneath it.
    (button.closest("dialog") || document.body).append(menu);
    const box = button.getBoundingClientRect();
    const gap = 6;
    const below = window.innerHeight - box.bottom - gap - 12;
    const above = box.top - gap - 12;
    const up = below < Math.min(menu.scrollHeight, 220) && above > below;
    menu.style.maxHeight = `${Math.max(120, Math.min(360, up ? above : below))}px`;
    menu.style.minWidth = `${Math.round(box.width)}px`;
    const width = Math.max(menu.offsetWidth, box.width);
    const left = Math.min(Math.max(8, box.right - width < 8 || box.left + width <= window.innerWidth - 8 ? box.left : box.right - width), window.innerWidth - width - 8);
    menu.style.left = `${Math.round(left)}px`;
    if (up) menu.style.bottom = `${Math.round(window.innerHeight - box.top + gap)}px`;
    else menu.style.top = `${Math.round(box.bottom + gap)}px`;
    menu.classList.toggle("up", up);

    menu.addEventListener("keydown", (event) => {
      const key = event.key;
      if (key === "ArrowDown") mark(active + 1);
      else if (key === "ArrowUp") mark(active - 1);
      else if (key === "Home") mark(0);
      else if (key === "End") mark(items.length - 1);
      else if (key === "Enter" || key === " ") choose(items[active]._option);
      else if (key === "Escape") closeOpen(true);
      else if (key === "Tab") { closeOpen(true); return; }
      else return;
      event.preventDefault();
      event.stopPropagation();
    });
    openMenu = { menu, button };
    button.setAttribute("aria-expanded", "true");
    mark(active);
    menu.focus({ preventScroll: true });
  }

  button.addEventListener("click", () => {
    if (openMenu && openMenu.button === button) closeOpen(true);
    else open();
  });
  button.addEventListener("keydown", (event) => {
    if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      event.preventDefault();
      open();
    }
  });
  paint();
}

function scan(root) {
  if (root.nodeType !== 1) return;
  if (root.matches("select")) enhance(root);
  root.querySelectorAll("select").forEach(enhance);
}

document.addEventListener("pointerdown", (event) => {
  if (!openMenu) return;
  if (openMenu.menu.contains(event.target) || openMenu.button.contains(event.target)) return;
  closeOpen(false);
}, true);
// The list is placed once, under its button: anything that moves the button closes it.
window.addEventListener("resize", () => closeOpen(false));
window.addEventListener("scroll", (event) => {
  if (openMenu && !openMenu.menu.contains(event.target)) closeOpen(false);
}, true);
// A window closed with Escape takes its list with it.
document.addEventListener("close", () => closeOpen(false), true);

scan(document.documentElement);
new MutationObserver((records) => {
  for (const record of records) record.addedNodes.forEach(scan);
}).observe(document.documentElement, { childList: true, subtree: true });
