import { render, screen } from '@testing-library/react'
import { expect, test } from 'vitest'
import App from './App.jsx'

test('renders the MOTOR foundation screen', () => {
  render(<App />)
  expect(screen.getByRole('heading', { name: 'MOTOR' })).toBeVisible()
  expect(screen.getByText('Vehicle Rental Management System')).toBeVisible()
  expect(screen.getByText('Frontend foundation initialized')).toBeVisible()
})
