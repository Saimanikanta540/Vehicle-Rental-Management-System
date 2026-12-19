import Button from '../components/ui/Button'
import ThemeToggle from '../components/ui/ThemeToggle'
import { BrandLogo, MobileNavigation, Navigation, SkipLink } from './Navigation'

const vehicles = { id: 'vehicles', label: 'Vehicles' }
const publicItems = [vehicles, { id: 'login', label: 'Sign In' }, { id: 'register', label: 'Register' }]
const customerItems = [
  vehicles,
  { id: 'bookings', label: 'My Bookings' },
  { id: 'notifications', label: 'Notifications' },
  { id: 'profile', label: 'My Profile' },
]

function Footer({ items, onNavigate }) {
  return (
    <footer className="border-t border-border bg-surface">
      <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-4 px-4 py-6 sm:px-6">
        <div className="flex flex-wrap items-center gap-4">
          <span className="title-md">MOTOR</span>
          <span className="body-sm text-secondary-text">© 2026 MOTOR. Self-drive vehicle rentals.</span>
        </div>
        <nav aria-label="Footer" className="flex flex-wrap gap-x-6 text-secondary-text">
          {items.map(item => (
            <button key={item.id} className="label-md min-h-10 hover:text-on-surface" type="button"
              onClick={() => onNavigate(item.id)}>{item.label}</button>
          ))}
        </nav>
      </div>
    </footer>
  )
}

export default function CustomerLayout({ authenticated = false, landing = false, active, destinations, onNavigate, onSignOut, children }) {
  const items = authenticated ? customerItems : publicItems
  const width = active === 'profile' ? 'max-w-3xl' : active === 'notifications' ? 'max-w-4xl' : 'max-w-7xl'
  return (
    <div className="flex min-h-[var(--shell-height,100dvh)] flex-col">
      <SkipLink />
      <header className="sticky top-0 z-30 border-b border-border bg-surface">
        <div className="mx-auto flex h-16 max-w-7xl items-center justify-between gap-2 px-4 sm:px-6">
          <div className={`flex items-center ${authenticated ? 'gap-6' : 'gap-10'}`}>
            <BrandLogo onHome={() => onNavigate('home')} />
            <div className="hidden md:block">
              <Navigation label="Customer navigation" items={authenticated ? items : [vehicles]}
                active={active} destinations={destinations} onNavigate={onNavigate} />
            </div>
          </div>
          <div className="flex items-center gap-3">
            <ThemeToggle />
            <div className="hidden items-center gap-3 md:flex">
              {authenticated ? <Button variant="secondary" onClick={onSignOut}>Sign Out</Button> : (
                <>
                  <Button variant="secondary" onClick={() => onNavigate('login')}>Sign In</Button>
                  <Button onClick={() => onNavigate('register')}>Register</Button>
                </>
              )}
            </div>
            <div className="md:hidden">
              <MobileNavigation title="MOTOR" items={items} active={active} onNavigate={onNavigate}
                onSignOut={authenticated ? onSignOut : undefined} />
            </div>
          </div>
        </div>
      </header>
      <main id="main" tabIndex={-1} className={landing ? 'min-w-0 flex-1 scroll-mt-20' : `mx-auto w-full flex-1 scroll-mt-20 px-4 py-8 sm:px-6 ${width} ${authenticated ? 'sm:py-12' : ''}`}>
        {children}
      </main>
      <Footer items={items} onNavigate={onNavigate} />
    </div>
  )
}
