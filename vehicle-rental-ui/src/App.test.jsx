import { afterEach, expect, test, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import ThemeProvider from './context/ThemeProvider'
import App from './DevelopmentPreview'

function showcase() {
  return render(<ThemeProvider><App /></ThemeProvider>)
}

afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  localStorage.clear()
  delete document.documentElement.dataset.theme
})

test('renders the MOTOR showcase and both foundation panels', async () => {
  const user = userEvent.setup()
  showcase()
  expect(screen.getByText('MOTOR')).toBeVisible()
  expect(screen.getByRole('heading', { name: 'Design system' })).toBeVisible()
  expect(screen.getByText('Headline large')).toBeVisible()
  await user.click(screen.getByRole('tab', { name: 'Colors' }))
  expect(screen.getByText('primary-tint')).toBeVisible()
})

test('uses system preference when the saved value is invalid', () => {
  vi.stubGlobal('matchMedia', () => ({ matches: true }))
  localStorage.setItem('motor-theme', 'invalid')
  showcase()
  expect(document.documentElement).toHaveAttribute('data-theme', 'dark')
})

test('switches themes and restores the selection on remount', async () => {
  const user = userEvent.setup()
  vi.stubGlobal('matchMedia', () => ({ matches: false }))
  const view = showcase()
  await user.click(screen.getByRole('button', { name: 'Switch to dark theme' }))
  expect(localStorage.getItem('motor-theme')).toBe('dark')
  view.unmount()
  showcase()
  expect(document.documentElement).toHaveAttribute('data-theme', 'dark')
  await user.click(screen.getByRole('button', { name: 'Switch to light theme' }))
  expect(document.documentElement).toHaveAttribute('data-theme', 'light')
})

test('still switches when storage is unavailable', async () => {
  vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error() })
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error() })
  showcase()
  await userEvent.click(screen.getByRole('button', { name: 'Switch to dark theme' }))
  expect(document.documentElement).toHaveAttribute('data-theme', 'dark')
})

test('opens a named dialog and restores trigger focus on cancel', async () => {
  // jsdom lacks native modal presentation. Chrome checks Escape and inertness.
  const user = userEvent.setup()
  showcase()
  const dialog = screen.getByRole('dialog', { hidden: true })
  dialog.showModal = () => { dialog.open = true }
  dialog.close = () => { dialog.open = false }
  const trigger = screen.getByRole('button', { name: 'Open dialog' })
  await user.click(trigger)
  expect(screen.getByRole('dialog', { name: 'Dialog preview' })).toBeVisible()
  await user.click(screen.getByLabelText('Example text'))
  await user.click(screen.getByRole('button', { name: 'Cancel' }))
  expect(screen.queryByRole('dialog')).toBeNull()
  expect(trigger).toHaveFocus()
})
