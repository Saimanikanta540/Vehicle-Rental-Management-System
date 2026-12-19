import { LoadingSpinner } from './Loading'

const variants = {
  primary: 'bg-primary text-on-primary',
  secondary: 'border border-border bg-surface-elevated text-on-surface hover:bg-background',
  tertiary: 'text-primary hover:bg-primary-tint',
  destructive: 'bg-error text-on-error',
}

export default function Button({ variant = 'primary', icon: Icon, children, loading = false,
  disabled, type = 'button', ...props }) {
  if (!children && !props['aria-label']) throw new Error('Icon buttons need an aria-label')
  const colors = disabled || loading ? 'bg-(--disabled) text-on-surface' : variants[variant]
  return (
    <button {...props} type={type} disabled={disabled || loading} aria-busy={loading}
      className={`action ${colors} ${children ? '' : 'w-10 px-0'}`}>
      {loading ? <LoadingSpinner /> : Icon && <Icon size={18} aria-hidden />}
      {children}
    </button>
  )
}
