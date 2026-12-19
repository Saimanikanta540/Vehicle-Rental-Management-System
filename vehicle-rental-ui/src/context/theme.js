import { createContext } from 'react'

export const ThemeContext = createContext(null)
export const themeKey = 'motor-theme'

export function initialTheme() {
  try {
    const saved = localStorage.getItem(themeKey)
    if (saved === 'light' || saved === 'dark') return saved
  } catch {
    // Storage may be blocked by browser privacy settings.
  }
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}
