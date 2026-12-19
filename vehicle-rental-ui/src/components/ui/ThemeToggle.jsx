import { useContext } from 'react'
import { Moon, Sun } from 'lucide-react'
import { ThemeContext } from '../../context/theme'
import Button from './Button'

export default function ThemeToggle() {
  const { theme, toggleTheme } = useContext(ThemeContext)
  const dark = theme === 'dark'
  return <Button variant="secondary" icon={dark ? Sun : Moon} onClick={toggleTheme}
    aria-label={dark ? 'Switch to light theme' : 'Switch to dark theme'} />
}
