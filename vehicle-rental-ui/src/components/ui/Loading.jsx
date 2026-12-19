import { LoaderCircle } from 'lucide-react'

export function LoadingSpinner() {
  return <span role="status" aria-label="Loading"><LoaderCircle aria-hidden size={18} className="animate-spin" /></span>
}

export function Skeleton() {
  return <div aria-hidden className="h-4 w-full animate-pulse rounded-sm bg-border" />
}

export function EmptyState({ children }) {
  return <p className="p-6 text-center text-secondary-text">{children}</p>
}
