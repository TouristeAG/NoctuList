// Strings for the PhotoBooth download page. Shares the language choice with the guest-list form
// and the profile-photo page.
export const TRANSLATIONS = {
  en: {
    title: "Your photos",
    loading: "Loading…",
    closedTitle: "Link unavailable",
    closedBody: "This link has expired or is not valid.",
    until: "Available until {date}",
    kept: "The association keeps a copy of these photos.",
    hint: "Open a photo, then press and hold it to save it to your phone.",
    download: "Download",
    downloadAll: "Download all",
    preparing: "Preparing…",
    photoAlt: "Photo {n} of {total}",
    missing: "Photo unavailable",
    close: "Close",
    previous: "Previous photo",
    next: "Next photo",
    lang: "Language",
  },
  fr: {
    title: "Vos photos",
    loading: "Chargement…",
    closedTitle: "Lien indisponible",
    closedBody: "Ce lien a expiré ou n'est pas valide.",
    until: "Disponible jusqu'au {date}",
    kept: "Les photos récupérées sont conservées par l'association.",
    hint: "Ouvrez une photo, puis appuyez longuement dessus pour l'enregistrer dans votre galerie.",
    download: "Télécharger",
    downloadAll: "Tout télécharger",
    preparing: "Préparation…",
    photoAlt: "Photo {n} sur {total}",
    missing: "Photo indisponible",
    close: "Fermer",
    previous: "Photo précédente",
    next: "Photo suivante",
    lang: "Langue",
  },
  es: {
    title: "Tus fotos",
    loading: "Cargando…",
    closedTitle: "Enlace no disponible",
    closedBody: "Este enlace ha caducado o no es válido.",
    until: "Disponible hasta el {date}",
    kept: "La asociación conserva una copia de estas fotos.",
    hint: "Abre una foto y mantenla pulsada para guardarla en tu galería.",
    download: "Descargar",
    downloadAll: "Descargar todas",
    preparing: "Preparando…",
    photoAlt: "Foto {n} de {total}",
    missing: "Foto no disponible",
    close: "Cerrar",
    previous: "Foto anterior",
    next: "Foto siguiente",
    lang: "Idioma",
  },
  de: {
    title: "Deine Fotos",
    loading: "Wird geladen…",
    closedTitle: "Link nicht verfügbar",
    closedBody: "Dieser Link ist abgelaufen oder ungültig.",
    until: "Verfügbar bis {date}",
    kept: "Der Verein behält eine Kopie dieser Fotos.",
    hint: "Öffne ein Foto und halte es gedrückt, um es in deiner Galerie zu sichern.",
    download: "Herunterladen",
    downloadAll: "Alle herunterladen",
    preparing: "Wird vorbereitet…",
    photoAlt: "Foto {n} von {total}",
    missing: "Foto nicht verfügbar",
    close: "Schließen",
    previous: "Vorheriges Foto",
    next: "Nächstes Foto",
    lang: "Sprache",
  },
  it: {
    title: "Le tue foto",
    loading: "Caricamento…",
    closedTitle: "Link non disponibile",
    closedBody: "Questo link è scaduto o non è valido.",
    until: "Disponibile fino a {date}",
    kept: "L'associazione conserva una copia di queste foto.",
    hint: "Apri una foto e tienila premuta per salvarla nella tua galleria.",
    download: "Scarica",
    downloadAll: "Scarica tutte",
    preparing: "Preparazione…",
    photoAlt: "Foto {n} di {total}",
    missing: "Foto non disponibile",
    close: "Chiudi",
    previous: "Foto precedente",
    next: "Foto successiva",
    lang: "Lingua",
  },
};

export const SUPPORTED = ["en", "fr", "es", "de", "it"];
const STORAGE_KEY = "noctulist-form-lang";

function readStored() {
  try {
    return (localStorage.getItem(STORAGE_KEY) || "").toLowerCase();
  } catch {
    return "";
  }
}

function browserLang() {
  const raw = (navigator.language || "en").slice(0, 2).toLowerCase();
  return SUPPORTED.includes(raw) ? raw : "en";
}

export function currentLang() {
  const stored = readStored();
  return SUPPORTED.includes(stored) ? stored : browserLang();
}

export function setLang(lang) {
  const next = SUPPORTED.includes(lang) ? lang : "en";
  try {
    localStorage.setItem(STORAGE_KEY, next);
  } catch {
    /* private mode: keep the choice for this visit only */
  }
  document.documentElement.lang = next;
  return next;
}

export function t(key, vars = {}) {
  const table = TRANSLATIONS[currentLang()] || TRANSLATIONS.en;
  let text = table[key] || TRANSLATIONS.en[key] || key;
  Object.entries(vars).forEach(([name, value]) => {
    text = text.replaceAll(`{${name}}`, String(value));
  });
  return text;
}

export function applyStaticI18n() {
  document.querySelectorAll("[data-i18n]").forEach((node) => {
    node.textContent = t(node.dataset.i18n);
  });
  document.querySelectorAll("[data-i18n-aria]").forEach((node) => {
    node.setAttribute("aria-label", t(node.dataset.i18nAria));
  });
  document.title = t("title");
  if (window.NoctuTheme) window.NoctuTheme.refreshLabels();
}
