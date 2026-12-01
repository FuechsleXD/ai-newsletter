import { useCallback, useSyncExternalStore } from 'react'

export type Theme = 'dark' | 'light'
const STORAGE_KEY = 'newsdigest.theme'
const listeners = new Set<() => void>()

function current(): Theme {
  return document.documentElement.classList.contains('dark') ? 'dark' : 'light'
}

/** Applies and stores the theme (public/theme-init.js applies it before the first paint). */
export function applyTheme(theme: Theme) {
  document.documentElement.classList.toggle('dark', theme === 'dark')
  document.documentElement.dataset.theme = theme
  try {
    window.localStorage.setItem(STORAGE_KEY, theme)
  } catch {
    // private window: the choice lasts for this page only
  }
  listeners.forEach((listener) => listener())
}

export function useTheme(): [Theme, (theme: Theme) => void] {
  const theme = useSyncExternalStore(
    (listener) => {
      listeners.add(listener)
      return () => listeners.delete(listener)
    },
    current,
    () => 'dark' as Theme,
  )
  const set = useCallback((next: Theme) => applyTheme(next), [])
  return [theme, set]
}
