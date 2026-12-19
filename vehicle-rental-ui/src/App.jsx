import { Component, startTransition, useLayoutEffect } from 'react'
import { Link, Navigate, Outlet, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from './context/auth'
import { destinations, findPage, homes, permittedDestination, sections } from './routes/catalog'
import CustomerLayout from './layouts/CustomerLayout'
import AuthLayout from './layouts/AuthLayout'
import { AdminLayout, StaffLayout } from './layouts/WorkspaceLayout'
import Alert from './components/ui/Alert'
import ThemeToggle from './components/ui/ThemeToggle'
import DevelopmentPreview from './DevelopmentPreview'

function PageTitle({ title }) {
  useLayoutEffect(() => {
    document.title = title + ' | MOTOR'
    document.getElementById('main')?.focus()
  }, [title])
  return null
}

function Recovery({ title, message, to = '/', action = 'Return home' }) {
  return (
    <main id="main" tabIndex={-1} className="mx-auto max-w-lg space-y-6 px-6 py-16">
      <PageTitle title={title} />
      <header className="flex items-center justify-between"><span className="title-lg">MOTOR</span><ThemeToggle /></header>
      <h1 className="headline-lg">{title}</h1>
      <Alert tone="error">{message}</Alert>
      <Link className="action bg-primary text-on-primary" to={to}>{action}</Link>
    </main>
  )
}

class Boundary extends Component {
  state = { failed: false }
  static getDerivedStateFromError() {
    return { failed: true }
  }
  render() {
    return this.state.failed
      ? <Recovery title="Something went wrong" message="This page could not be displayed." />
      : this.props.children
  }
}

function Placeholder({ title, workspace = false }) {
  const { status, authenticated, role } = useAuth()
  return (
    <div className="space-y-4">
      <PageTitle title={title} />
      {!workspace && <h1 className="headline-lg">{title}</h1>}
      {title === 'Sign In' && status === 'expired' &&
        <Alert tone="warning" title="Session expired">Sign in again to continue.</Alert>}
      <p className="text-secondary-text">
        {title === 'Customer Lookup' ? 'Known customer ID lookup only. ' : ''}
        Feature placeholder. This page is not yet implemented.
      </p>
      {title === 'Vehicle Rental Management System' &&
        <Link className="action bg-primary text-on-primary" to={homes[role] ?? '/login'}>
          {authenticated ? 'Open workspace' : 'Sign In'}
        </Link>}
      {title === 'Sign In' && <Link className="text-primary" to="/register">Register</Link>}
      {title === 'Register' && <Link className="text-primary" to="/login">Sign In</Link>}
    </div>
  )
}

function Shell({ section }) {
  const { authenticated, role, signOut } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const paths = destinations[role] ?? destinations.CUSTOMER
  const controls = {
    destinations: paths,
    onNavigate: id => navigate(paths[id]),
    onSignOut: () => startTransition(() => {
      signOut()
      navigate('/', { replace: true })
    }),
  }

  if (section === 'auth') {
    if (authenticated) {
      const target = permittedDestination(location.state?.from, role) ?? homes[role]
      return <Navigate replace to={target} />
    }
    return <AuthLayout onNavigate={controls.onNavigate}><Outlet /></AuthLayout>
  }
  if (section === 'public') {
    if (authenticated && role !== 'CUSTOMER') {
      return <AuthLayout footerLabel="Open workspace" onNavigate={id => navigate(id === 'home' ? '/' : homes[role])}><Outlet /></AuthLayout>
    }
    return <CustomerLayout {...controls} authenticated={authenticated}
      destinations={destinations.CUSTOMER} onNavigate={id => navigate(destinations.CUSTOMER[id])}>
      <Outlet />
    </CustomerLayout>
  }
  // Never copy a malformed path, query string or fragment into history state.
  const page = findPage(location.pathname, section)
  if (!page) {
    return <Recovery title="Page not found" message="Check the address or return home." />
  }
  if (!authenticated) {
    return <Navigate replace to="/login" state={{ from: location.pathname }} />
  }
  if (!permittedDestination(location.pathname, role)) return <Navigate replace to="/forbidden" />

  const [, title, active] = page
  const Layout = { ADMIN: AdminLayout, STAFF: StaffLayout, CUSTOMER: CustomerLayout }[role]
  return <Layout {...controls} authenticated active={active} title={title}><Outlet /></Layout>
}

export default function App() {
  const { role } = useAuth()
  const location = useLocation()
  return (
    <Boundary key={location.key}>
      <Routes>
        <Route element={<Shell section="public" />}>
          <Route path="/" element={<Placeholder title="Vehicle Rental Management System" />} />
        </Route>
        <Route element={<Shell section="auth" />}>
          <Route path="/login" element={<Placeholder title="Sign In" />} />
          <Route path="/register" element={<Placeholder title="Register" />} />
        </Route>
        {Object.entries(sections).map(([section, pages]) => (
          <Route key={section} element={<Shell section={section} />}>
            {pages.map(([path, title]) => (
              <Route key={path} path={path} element={<Placeholder title={title} workspace={role === 'ADMIN' || role === 'STAFF'} />} />
            ))}
          </Route>
        ))}
        <Route path="/forbidden" element={<Recovery title="Access denied"
          message="Your role cannot access this page." to={homes[role] ?? '/'} action="Return to permitted area" />} />
        {import.meta.env.DEV && <Route path="/dev/showcase" element={<DevelopmentPreview />} />}
        <Route path="*" element={<Recovery title="Page not found" message="Check the address or return home." />} />
      </Routes>
    </Boundary>
  )
}
