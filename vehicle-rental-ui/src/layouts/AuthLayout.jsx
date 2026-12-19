import ThemeToggle from '../components/ui/ThemeToggle'
import { BrandLogo, SkipLink } from './Navigation'

export default function AuthLayout({ visual, onNavigate, children, footerLabel = 'Browse Vehicles' }) {
  return (
    <div className={`grid min-h-[var(--shell-height,100dvh)] bg-surface ${visual ? 'lg:grid-cols-2' : ''}`}>
      <SkipLink />
      {visual && <aside className="relative hidden overflow-hidden border-r border-border bg-background lg:block">
        {visual}
      </aside>}
      <div className="flex min-w-0 flex-col justify-between gap-8 p-6 sm:px-12 sm:py-8">
        <header className="flex items-center justify-between">
          <BrandLogo onHome={() => onNavigate('home')} />
          <ThemeToggle />
        </header>
        <main id="main" tabIndex={-1} className="mx-auto w-full max-w-md focus-visible:outline-none">{children}</main>
        <footer className="body-sm flex flex-wrap items-center justify-between gap-4 border-t border-border pt-4 text-secondary-text">
          <span>© 2026 MOTOR. Self-drive vehicle rentals.</span>
          <button type="button" className="label-md min-h-10 hover:text-on-surface" onClick={() => onNavigate('vehicles')}>
            {footerLabel}
          </button>
        </footer>
      </div>
    </div>
  )
}
