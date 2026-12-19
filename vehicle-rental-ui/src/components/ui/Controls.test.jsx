import { useState } from 'react'
import { expect, test, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Plus } from 'lucide-react'
import Alert from './Alert'
import Button from './Button'
import { StatusBadge } from './Badge'
import InputField from './InputField'
import Table from './Table'
import Tabs from './Tabs'
import { LoadingSpinner, Skeleton } from './Loading'

test('icon button is named, clickable and does not submit by default', async () => {
  const click = vi.fn()
  render(<Button icon={Plus} aria-label="Add" onClick={click} />)
  const button = screen.getByRole('button', { name: 'Add' })
  expect(button).toHaveAttribute('type', 'button')
  await userEvent.click(button)
  expect(click).toHaveBeenCalledOnce()
})

test('disabled and busy actions block clicks', async () => {
  const click = vi.fn()
  render(<><Button disabled onClick={click}>Edit</Button><Button loading onClick={click}>Save</Button></>)
  for (const button of screen.getAllByRole('button')) await userEvent.click(button)
  expect(screen.getByRole('button', { name: /Save/ })).toHaveAttribute('aria-busy', 'true')
  expect(click).not.toHaveBeenCalled()
})

test('status remains meaningful without color', () => {
  render(<StatusBadge status="PENDING_PAYMENT" />)
  expect(screen.getByText('Pending payment')).toBeVisible()
})

test('alerts announce errors and ordinary updates separately', () => {
  render(<><Alert tone="error" title="Invalid transition">Try again</Alert><Alert>Updated</Alert></>)
  expect(screen.getByRole('alert')).toHaveTextContent('Invalid transition')
  expect(screen.getByRole('status')).toHaveTextContent('Updated')
})

test('labels, instructions and errors are associated with the native input', () => {
  const view = render(<InputField label="Name" helper="Your full name" required />)
  const input = screen.getByRole('textbox', { name: /Name/ })
  expect(input).toBeRequired()
  expect(input).toHaveAccessibleDescription('Your full name')
  view.rerender(<InputField label="Name" error="Missing name" />)
  expect(input).toBeInvalid()
  expect(input).toHaveAccessibleDescription('Missing name')
})

test('table retains column headers when empty', () => {
  const props = { caption: 'Samples', columns: [{ key: 'name', label: 'Name' }] }
  const view = render(<Table {...props} rows={[{ id: 1, name: 'Example' }]} />)
  expect(screen.getByRole('table', { name: 'Samples' })).toBeVisible()
  expect(screen.getByRole('cell')).toHaveTextContent('Example')
  view.rerender(<Table {...props} rows={[]} />)
  expect(screen.getByRole('columnheader')).toHaveTextContent('Name')
  expect(screen.getByText('No entries')).toBeVisible()
})

test('arrow keys wrap and skip disabled tabs, Home and End select panels', async () => {
  function Demo() {
    const [value, select] = useState('a')
    return <Tabs label="Examples" value={value} onChange={select} items={[
      { key: 'a', title: 'First', content: 'One' },
      { key: 'b', title: 'Unavailable', disabled: true },
      { key: 'c', title: 'Last', content: 'Three' },
    ]} />
  }
  const user = userEvent.setup()
  render(<Demo />)
  await user.tab()
  await user.keyboard('{ArrowRight}')
  expect(screen.getByRole('tab', { selected: true })).toHaveFocus()
  expect(screen.getByRole('tabpanel')).toHaveTextContent('Three')
  await user.keyboard('{ArrowRight}')
  expect(screen.getByRole('tabpanel')).toHaveTextContent('One')
  await user.keyboard('{End}')
  expect(screen.getByRole('tabpanel')).toHaveTextContent('Three')
  await user.keyboard('{Home}')
  expect(screen.getByRole('tabpanel')).toHaveTextContent('One')
})

test('loading state is announced without extra skeleton text', () => {
  render(<><LoadingSpinner /><Skeleton /></>)
  expect(screen.getByRole('status', { name: 'Loading' })).toBeVisible()
})
