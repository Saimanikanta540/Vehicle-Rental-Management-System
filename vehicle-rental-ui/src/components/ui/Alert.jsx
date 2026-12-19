import { CircleAlert, CircleCheck, Info, TriangleAlert } from 'lucide-react'

const variants = {
  info: [Info, 'bg-primary-tint text-on-primary-tint'],
  success: [CircleCheck, 'bg-success-surface text-on-success-surface'],
  warning: [TriangleAlert, 'bg-warning-surface text-on-warning-surface'],
  error: [CircleAlert, 'bg-error-surface text-on-error-surface'],
}

export default function Alert({ tone = 'info', title, children }) {
  const [Icon, colors] = variants[tone]
  return (
    <div role={tone === 'error' ? 'alert' : 'status'}
      className={`flex items-start gap-3 rounded-lg border border-current/20 p-4 ${colors}`}>
      <Icon aria-hidden size={20} className="shrink-0" />
      <div>{title && <strong className="block">{title}</strong>}{children}</div>
    </div>
  )
}
