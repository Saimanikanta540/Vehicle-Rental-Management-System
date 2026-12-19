import { useEffect, useId, useState } from 'react'
import { Menu } from 'lucide-react'
import { Link } from 'react-router-dom'
import Button from '../components/ui/Button'
import Modal from '../components/ui/Modal'

export function BrandLogo({ role, onHome }) {
  return (
    <button type="button" onClick={onHome} className="flex min-h-10 items-baseline gap-2 py-2">
      <span className="title-lg tracking-tight">MOTOR</span>
      {role && <span className="label-sm uppercase tracking-wider text-secondary-text">{role}</span>}
    </button>
  )
}

export function SkipLink() {
  return (
    <a href="#main" className="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-50 focus:rounded-md focus:bg-primary focus:p-3 focus:text-on-primary">
      Skip to content
    </a>
  )
}

export function Navigation({ label, items, active, onNavigate, destinations, vertical = false }) {
  const Item = destinations ? Link : 'button'
  return (
    <nav aria-label={label} className={vertical ? 'grid gap-1' : 'flex items-center gap-6'}>
      {items.map(({ id, label, icon: Icon }) => (
        <Item key={id} aria-current={active === id ? 'page' : undefined}
          {...(destinations ? { to: destinations[id] } : { type: 'button', onClick: () => onNavigate(id) })}
          className={`label-lg flex items-center gap-3 text-left hover:text-primary
            aria-[current=page]:font-semibold ${vertical
              ? 'min-h-11 rounded-md px-3 text-secondary-text hover:bg-background aria-[current=page]:bg-primary-tint aria-[current=page]:text-on-primary-tint'
              : 'min-h-10 text-on-surface aria-[current=page]:text-primary'}`}>
          {Icon && <Icon size={20} aria-hidden />}
          {label}
        </Item>
      ))}
    </nav>
  )
}

export function MobileNavigation({ title, items, active, onNavigate, onSignOut }) {
  const [open, setOpen] = useState(false)
  const id = useId()

  useEffect(() => {
    if (!open) return
    // A hidden modal still makes the desktop page inert.
    function closeHiddenDrawer() {
      if (!document.getElementById(id)?.getClientRects().length) setOpen(false)
    }
    window.addEventListener('resize', closeHiddenDrawer)
    return () => window.removeEventListener('resize', closeHiddenDrawer)
  }, [open, id])

  return (
    <>
      <Button icon={Menu} variant="tertiary" aria-label="Open navigation" aria-controls={id}
        aria-expanded={open} onClick={() => setOpen(true)} />
      <Modal drawer id={id} title={title} open={open} onClose={() => setOpen(false)}>
        <Navigation vertical label="Mobile navigation" items={items} active={active}
          onNavigate={destination => {
            setOpen(false)
            onNavigate(destination)
          }} />
        {onSignOut && <Button variant="secondary" onClick={() => {
          setOpen(false)
          onSignOut()
        }}>Sign Out</Button>}
      </Modal>
    </>
  )
}
