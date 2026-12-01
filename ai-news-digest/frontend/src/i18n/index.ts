import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'
import de from './de.json'
import en from './en.json'

export const LANGUAGES = ['de', 'en'] as const
export type Language = (typeof LANGUAGES)[number]

const STORAGE_KEY = 'newsdigest.language'

function readStored(): string | null {
  try {
    return window.localStorage.getItem(STORAGE_KEY)
  } catch {
    return null
  }
}

/** Stored choice, otherwise the browser language if German or English, otherwise German. */
export function initialLanguage(): Language {
  const stored = readStored()
  if (stored === 'de' || stored === 'en') return stored
  const browser = typeof navigator === 'undefined' ? '' : navigator.language.slice(0, 2)
  return browser === 'en' ? 'en' : 'de'
}

export function changeLanguage(language: Language) {
  try {
    window.localStorage.setItem(STORAGE_KEY, language)
  } catch {
    // private window: the choice lasts for this page only
  }
  void i18n.changeLanguage(language)
}

void i18n.use(initReactI18next).init({
  resources: { de: { translation: de }, en: { translation: en } },
  lng: initialLanguage(),
  fallbackLng: 'de',
  interpolation: { escapeValue: false },
  returnNull: false,
})

i18n.on('languageChanged', (language) => {
  document.documentElement.lang = language
})
document.documentElement.lang = i18n.language

export default i18n
