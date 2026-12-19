import { useLayoutEffect, useState } from 'react'
import { initialTheme, ThemeContext, themeKey } from './theme'

export default function ThemeProvider({ children }) {
  const [theme, setTheme] = useState(initialTheme)

  useLayoutEffect(() => {
    document.documentElement.dataset.theme = theme
  }, [theme])

  function toggleTheme() {
    const next = theme === 'dark' ? 'light' : 'dark'
    setTheme(next)
    try {
      localStorage.setItem(themeKey, next)
    } catch {
      // Keep the selection for this session.
    }
  }

  return <ThemeContext value={{ theme, toggleTheme }}>{children}</ThemeContext>
}
