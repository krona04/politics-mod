(() => {
  const { siteRoot, page, autoLocale } = document.currentScript.dataset;
  const root = new URL(siteRoot, document.baseURI);
  const choices = [...document.querySelectorAll(".language-menu a[data-locale]")];
  const supported = new Set(choices.map((link) => link.dataset.locale));
  const defaults = new Map(choices.map((link) => [link.dataset.locale.split("-")[0], link.dataset.locale]));
  const storageKey = "politicsmod.language";

  function languageFor(preference) {
    try {
      const locale = new Intl.Locale(preference);
      const { language, region, script } = locale;
      const exact = locale.baseName.toLowerCase();
      if (supported.has(exact)) return exact;
      if (language === "pt") return region === "BR" ? "pt-br" : "pt-pt";
      if (language === "zh") {
        if (script === "Hant") return "zh-tw";
        if (script === "Hans") return "zh-cn";
        return ["TW", "HK", "MO"].includes(region) ? "zh-tw" : "zh-cn";
      }
      return defaults.get(language);
    } catch {
      return undefined;
    }
  }

  for (const link of choices) {
    link.addEventListener("click", () => {
      updateLinks();
      try {
        localStorage.setItem(storageKey, link.dataset.locale);
      } catch {
        // The link still opens the chosen language when browser storage is blocked.
      }
    });
  }

  function updateLinks() {
    for (const link of choices) {
      const target = new URL(link.href);
      target.search = location.search;
      target.hash = location.hash;
      link.href = target.href;
    }
  }
  updateLinks();
  window.addEventListener("hashchange", updateLinks);

  if (autoLocale !== "true") return;

  let preferred;
  try {
    preferred = localStorage.getItem(storageKey);
  } catch {
    // Browser language still works when storage is blocked.
  }
  const locale = supported.has(preferred)
    ? preferred
    : [...(navigator.languages || []), navigator.language].map(languageFor).find(Boolean) || "en-us";

  if (locale === document.documentElement.lang.toLowerCase()) return;

  const destination = new URL(`lang/${locale}/${page}`, root);
  destination.search = location.search;
  destination.hash = location.hash;
  location.replace(destination.href);
})();
