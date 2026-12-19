import { useState } from 'react'
import ComponentShowcase from './ComponentShowcase'
import AuthLayout from './layouts/AuthLayout'
import CustomerLayout from './layouts/CustomerLayout'
import { AdminLayout, StaffLayout } from './layouts/WorkspaceLayout'

const previews = {
  components: 'Component showcase',
  public: 'Public customer',
  customer: 'Authenticated customer',
  auth: 'Authentication',
  admin: 'Administrator',
  staff: 'Staff',
}

const titles = {
  home: 'MOTOR', vehicles: 'Vehicles', bookings: 'My Bookings',
  notifications: 'Notifications', profile: 'My Profile',
  login: 'Sign In', register: 'Register',
}

export default function DevelopmentPreview() {
  const [preview, setPreview] = useState('components')
  const [active, setActive] = useState('home')
  const [message, setMessage] = useState('')

  function selectPreview(next) {
    setPreview(next)
    setActive(({ public: 'home', auth: 'login', customer: 'bookings' })[next] ?? 'overview')
    setMessage('')
  }

  function navigate(id) {
    if (preview === 'public' || preview === 'auth') {
      if (id === 'vehicles') {
        selectPreview('auth')
        setMessage('Sign in to browse the live fleet.')
        return
      }
      selectPreview(id === 'home' ? 'public' : 'auth')
    }
    setActive(id)
    setMessage('')
  }

  function signOut() {
    selectPreview('public')
    setMessage('Sign Out preview complete. No session was changed.')
  }

  const controls = { active, onNavigate: navigate, onSignOut: signOut }
  const Workspace = preview === 'admin' ? AdminLayout : StaffLayout
  const sample = (
    <div className="space-y-2">
      <h1 className="headline-lg">{titles[active]}</h1>
      <p role="status" className="text-secondary-text">
        {message || (preview === 'public' ? 'Public layout preview. Sign in to browse vehicles.' : 'Layout preview only.')}
      </p>
    </div>
  )

  return (
    <div className="[--shell-height:calc(100dvh-3rem)]">
      <label className="label-md flex h-12 items-center justify-center gap-3 border-b border-border bg-primary-tint text-on-primary-tint">
        Preview
        <select value={preview} onChange={event => selectPreview(event.target.value)}
          className="rounded-md border border-secondary-text bg-surface px-2 py-1 text-on-surface">
          {Object.entries(previews).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
        </select>
      </label>
      {preview === 'components' && <ComponentShowcase />}
      {(preview === 'public' || preview === 'customer') &&
        <CustomerLayout {...controls} authenticated={preview === 'customer'}>{sample}</CustomerLayout>}
      {preview === 'auth' &&
        <AuthLayout onNavigate={navigate} visual={
          <p className="title-lg absolute bottom-0 w-full border-t border-border p-10 text-secondary-text">
            Editorial panel preview
          </p>
        }>{sample}</AuthLayout>}
      {(preview === 'admin' || preview === 'staff') &&
        <Workspace {...controls} description={active === 'customers'
          ? 'Preview only. Customer profiles require a known customer ID.'
          : 'Workspace layout preview only.'} />}
    </div>
  )
}
