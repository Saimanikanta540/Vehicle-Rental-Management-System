import { useEffect, useId, useRef } from 'react'
import { X, TriangleAlert } from 'lucide-react'
import Button from './Button'

export default function Modal({ open, onClose, title, description, children, footer, confirmation = false }) {
  const dialog = useRef(null)
  const id = useId()

  useEffect(() => {
    if (!open) return
    const element = dialog.current
    const trigger = document.activeElement
    element.showModal()
    return () => {
      element.close()
      trigger?.focus()
    }
  }, [open])

  return (
    <dialog ref={dialog} role={confirmation ? 'alertdialog' : 'dialog'}
      aria-labelledby={id} aria-describedby={description ? id + '-description' : undefined}
      onCancel={event => { event.preventDefault(); onClose() }}
      className="panel raised m-auto w-[min(30rem,92vw)] space-y-4 p-6">
      <header className="flex items-center gap-3">
        {confirmation && <TriangleAlert className="text-error" aria-hidden />}
        <h2 id={id} className="title-lg flex-1">{title}</h2>
        <Button icon={X} aria-label="Close dialog" variant="tertiary" onClick={onClose} />
      </header>
      {description && <p id={id + '-description'} className="text-secondary-text">{description}</p>}
      {children}
      {footer && <footer className="flex flex-wrap justify-end gap-3">{footer}</footer>}
    </dialog>
  )
}
