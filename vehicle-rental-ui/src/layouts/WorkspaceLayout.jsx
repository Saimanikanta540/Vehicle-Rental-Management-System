import { useId, useRef, useState } from 'react'
import { BarChart3, CalendarCheck, CalendarDays, Car, CarFront, ChevronDown, CircleUserRound, LayoutDashboard, Users } from 'lucide-react'
import ThemeToggle from '../components/ui/ThemeToggle'
import { BrandLogo, MobileNavigation, Navigation, SkipLink } from './Navigation'

const overview = { id: 'overview', label: 'Overview', icon: LayoutDashboard }
const admin = [
  overview,
  { id: 'vehicles', label: 'Vehicles', icon: Car },
  { id: 'bookings', label: 'Bookings', icon: CalendarDays },
  { id: 'customers', label: 'Customer Lookup', icon: Users },
  { id: 'reports', label: 'Reports', icon: BarChart3 },
]
const staff = [
  overview,
  { id: 'pickups', label: 'Upcoming Pickups', icon: CalendarCheck },
  { id: 'rentals', label: 'Active Rentals', icon: CarFront },
  { id: 'availability', label: 'Vehicle Availability', icon: Car },
]

function AccountMenu({ shortcut, onNavigate, onSignOut, accountLabel = 'Account', notifications }) {
  const [open, setOpen] = useState(false)
  const id = useId()
  const trigger = useRef(null)
  function close() {
    setOpen(false)
    trigger.current.focus()
  }
  return (
    <div className="relative" onBlur={event => {
      if (!event.currentTarget.contains(event.relatedTarget)) setOpen(false)
    }} onKeyDown={event => {
      if (event.key === 'Escape' && open) close()
    }}>
      <button ref={trigger} type="button" aria-expanded={open} aria-controls={id}
        className="label-md flex min-h-10 items-center gap-2 rounded-md border border-border bg-surface-elevated px-3 hover:bg-background"
        onClick={() => setOpen(!open)}>
        <CircleUserRound size={18} aria-hidden className="min-[26rem]:hidden" />
        <span className="max-[26rem]:sr-only max-w-24 truncate sm:max-w-48">{accountLabel}</span>
        <ChevronDown size={16} aria-hidden className="max-[26rem]:hidden" />
      </button>
      <div id={id} hidden={!open} className="panel raised absolute right-0 top-full mt-2 w-52 p-1">
        <button type="button" className="w-full rounded-md p-3 text-left hover:bg-primary-tint"
          onClick={() => { close(); onNavigate(shortcut.id) }}>{shortcut.label}</button>
        {notifications && <button type="button" className="w-full rounded-md p-3 text-left hover:bg-primary-tint"
          onClick={() => { close(); onNavigate('notifications') }}>Notifications</button>}
        <button type="button" className="w-full rounded-md p-3 text-left hover:bg-primary-tint"
          onClick={() => { close(); onSignOut() }}>Sign Out</button>
      </div>
    </div>
  )
}

function WorkspaceLayout({ role, heading, items, shortcut, active, title, description, breadcrumbs,
  accountLabel, onNavigate, onSignOut, destinations, children }) {
  const navigation = { items, active, onNavigate }
  const home = () => onNavigate('overview')
  return (
    <div className="flex min-h-[var(--shell-height,100dvh)] flex-col lg:flex-row">
      <SkipLink />
      <aside className="hidden w-64 shrink-0 border-r border-border bg-surface lg:block">
        <div className="flex h-16 items-center border-b border-border px-5">
          <BrandLogo role={role} onHome={home} />
        </div>
        <div className="p-3">
          <Navigation {...navigation} destinations={destinations} vertical label={role + ' navigation'} />
        </div>
      </aside>
      <div className="min-w-0 flex-1">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between gap-2 border-b border-border bg-surface px-4 sm:px-6">
          <div className="flex items-center gap-1 lg:hidden">
            <MobileNavigation {...navigation} title={'MOTOR ' + role} />
            <BrandLogo role={role} onHome={home} />
          </div>
          <span className="label-lg hidden text-secondary-text lg:block">{heading}</span>
          <div className="flex items-center gap-2 sm:gap-3">
            <ThemeToggle />
            <AccountMenu {...{ shortcut, accountLabel, onNavigate, onSignOut }} notifications={destinations?.notifications} />
          </div>
        </header>
        <main id="main" tabIndex={-1} className="mx-auto flex w-full max-w-7xl scroll-mt-20 flex-col gap-6 p-4 sm:p-6 lg:p-8">
          {breadcrumbs && <nav aria-label="Breadcrumb" className="label-sm text-secondary-text">{breadcrumbs}</nav>}
          <div className="space-y-1 wrap-anywhere">
            <h1 className="headline-lg">{title ?? items.find(item => item.id === active)?.label}</h1>
            {description && <p className="body-md text-secondary-text">{description}</p>}
          </div>
          {children}
        </main>
      </div>
    </div>
  )
}

export function AdminLayout(props) {
  return <WorkspaceLayout {...props} role="Admin" heading="Administration" items={admin}
    shortcut={admin.find(item => item.id === 'customers')} />
}

export function StaffLayout(props) {
  return <WorkspaceLayout {...props} role="Staff" heading="Staff Operations" items={staff}
    shortcut={staff.find(item => item.id === 'availability')} />
}
