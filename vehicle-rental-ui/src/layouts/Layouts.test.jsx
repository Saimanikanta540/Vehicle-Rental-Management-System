import { afterEach, expect, test } from 'vitest'
import { render, screen, within, fireEvent } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import App from '../DevelopmentPreview'
import ThemeProvider from '../context/ThemeProvider'
import { AdminLayout } from './WorkspaceLayout'

afterEach(() => {
  localStorage.clear()
  delete document.documentElement.dataset.theme
})

async function preview(name) {
  const user = userEvent.setup()
  render(<ThemeProvider><App /></ThemeProvider>)
  await user.selectOptions(screen.getByRole('combobox', { name: 'Preview' }), name)
  return user
}

function navigation(name) {
  return within(screen.getByRole('navigation', { name }))
}

function mockDrawer(toggle) {
  const dialog = document.getElementById(toggle.getAttribute('aria-controls'))
  dialog.showModal = () => { dialog.open = true }
  dialog.close = () => { dialog.open = false }
  return dialog
}

test('resize keeps a visible drawer open and releases a hidden modal', async () => {
  const user = await preview('admin')
  const trigger = screen.getByRole('button', { name: 'Open navigation' })
  const drawer = mockDrawer(trigger)
  await user.click(trigger)
  drawer.getClientRects = () => [new DOMRect()]
  fireEvent.resize(window)
  expect(trigger).toHaveAttribute('aria-expanded', 'true')
  drawer.getClientRects = () => []
  fireEvent.resize(window)
  expect(trigger).toHaveAttribute('aria-expanded', 'false')
  expect(drawer).not.toHaveAttribute('open')
})

test('public browsing previews sign in and supports returning to the public header', async () => {
  const user = await preview('public')
  expect(screen.getByRole('banner')).toHaveTextContent('Register')
  await user.click(navigation('Customer navigation').getByText('Vehicles'))
  expect(screen.getByRole('heading', { name: 'Sign In' })).toBeVisible()
  expect(screen.getByRole('status')).toHaveTextContent('Sign in to browse')
  await user.click(screen.getByRole('button', { name: 'MOTOR' }))
  expect(screen.getByRole('combobox')).toHaveValue('public')
})

test('customer navigation and footer update the current destination', async () => {
  const user = await preview('customer')
  const nav = navigation('Customer navigation')
  expect(nav.getByText('My Bookings')).toHaveAttribute('aria-current', 'page')
  await user.click(navigation('Footer').getByText('Notifications'))
  expect(nav.getByText('Notifications')).toHaveAttribute('aria-current', 'page')
  expect(nav.getByText('My Profile')).toBeVisible()
  await user.click(screen.getByRole('button', { name: 'Sign Out' }))
  expect(screen.getByRole('status')).toHaveTextContent('No session was changed')
})

test('administrator lookup is limited to a known ID', async () => {
  const user = await preview('admin')
  const nav = navigation('Admin navigation')
  expect(nav.getByText('Reports')).toBeVisible()
  await user.click(nav.getByText('Customer Lookup'))
  expect(screen.getByRole('main')).toHaveTextContent('known customer ID')
  expect(screen.queryByText('Upcoming Pickups')).toBeNull()
})

test('staff destinations exclude admin controls and detail operations', async () => {
  const user = await preview('staff')
  const nav = navigation('Staff navigation')
  expect(nav.getAllByRole('button').map(button => button.textContent)).toEqual([
    'Overview', 'Upcoming Pickups', 'Active Rentals', 'Vehicle Availability',
  ])
  await user.click(nav.getByText('Active Rentals'))
  expect(nav.getByText('Active Rentals')).toHaveAttribute('aria-current', 'page')
  await user.click(screen.getByRole('button', { name: 'Account' }))
  expect(screen.queryByText(/Reports|Customer Lookup|Feedback/)).toBeNull()
})

test('account disclosure closes on Escape and returns focus', async () => {
  const user = await preview('admin')
  const button = screen.getByRole('button', { name: 'Account' })
  await user.click(button)
  expect(button).toHaveAttribute('aria-expanded', 'true')
  await user.tab()
  await user.keyboard('{Escape}')
  expect(button).toHaveFocus()
  expect(button).toHaveAttribute('aria-expanded', 'false')
})

test.each(['public', 'customer', 'admin', 'staff'])('%s mobile navigation opens and cancels', async name => {
  const user = await preview(name)
  const toggle = screen.getByRole('button', { name: 'Open navigation' })
  const dialog = mockDrawer(toggle)
  await user.click(toggle)
  expect(toggle).toHaveAttribute('aria-expanded', 'true')
  expect(navigation('Mobile navigation').getAllByRole('button').length).toBeGreaterThan(1)
  fireEvent(dialog, new Event('cancel', { cancelable: true }))
  expect(toggle).toHaveAttribute('aria-expanded', 'false')
  expect(toggle).toHaveFocus()
})

test('workspace composes a detail title, breadcrumb and page body', () => {
  render(<ThemeProvider>
    <AdminLayout active="bookings" title="Example detail" breadcrumbs="Parent">
      <p>Example content</p>
    </AdminLayout>
  </ThemeProvider>)
  expect(navigation('Breadcrumb').getByText('Parent')).toBeVisible()
  expect(screen.getByRole('heading')).toHaveTextContent('Example detail')
  expect(screen.getByRole('main')).toHaveTextContent('Example content')
  expect(screen.getByText('Skip to content')).toHaveAttribute('href', '#main')
})

test('the same theme survives preview changes', async () => {
  const user = await preview('auth')
  await user.click(screen.getByRole('button', { name: 'Switch to dark theme' }))
  await user.selectOptions(screen.getByRole('combobox'), 'staff')
  expect(screen.getByRole('button', { name: 'Switch to light theme' })).toBeVisible()
})
