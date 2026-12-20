// NoctuSpace-Temps: puts the look chosen on this device on <html> before the first paint.
// Classic script in <head>; the list of looks lives in portal-styles.js.
(function () {
  "use strict";
  try {
    var style = localStorage.getItem("ns-style");
    if (/^(aff|sui|edi|bru|aur|blo|sil)$/.test(style || "")) {
      document.documentElement.setAttribute("data-style", style);
      // The looks' typefaces; portal-styles.js adds the same sheet when a look is picked later.
      var fonts = document.createElement("link");
      fonts.rel = "stylesheet";
      fonts.id = "nst-fonts";
      fonts.href = "/portal-style-fonts.css?v=nst-2";
      document.head.appendChild(fonts);
    }
  } catch (e) {
    /* private mode: the page keeps its base look */
  }
})();
