const tones = {
  success: 'bg-success-surface text-on-success-surface',
  warning: 'bg-warning-surface text-on-warning-surface',
  error: 'bg-error-surface text-on-error-surface',
  info: 'bg-primary-tint text-on-primary-tint',
  neutral: 'bg-background text-on-background',
}

export function Badge({ children, tone = 'neutral', dot = false }) {
  return (
    <span className={`label-sm inline-flex items-center gap-1 rounded-sm px-2 py-1 tabular-nums ${tones[tone]}`}>
      {dot && <span aria-hidden className="size-1.5 rounded-full bg-current" />}
      {children}
    </span>
  )
}

const statuses = {
  PENDING_PAYMENT: 'warning', CONFIRMED: 'success', PICKED_UP: 'info',
  RETURNED: 'neutral', CANCELLED: 'error', EXPIRED: 'warning',
  AVAILABLE: 'success', MAINTENANCE: 'warning', RETIRED: 'neutral',
  PROCESSING: 'warning', SUCCESSFUL: 'success', FAILED: 'error', REFUNDED: 'info',
}

export function StatusBadge({ status }) {
  const label = status.replaceAll('_', ' ').toLowerCase()
  return <Badge dot tone={statuses[status]}>{label[0].toUpperCase() + label.slice(1)}</Badge>
}
