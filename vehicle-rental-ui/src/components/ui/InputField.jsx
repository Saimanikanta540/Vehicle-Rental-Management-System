import { useId } from 'react'

export default function InputField({ label, helper, error, leading: Leading, trailing: Trailing, action, ...props }) {
  const generated = useId()
  const id = props.id ?? generated
  return (
    <div className="grid min-w-0 gap-2">
      <label className="label-lg" htmlFor={id}>{label}{props.required && ' *'}</label>
      <div className="relative">
        {Leading && <Leading aria-hidden size={18} className="pointer-events-none absolute top-3 left-3 text-secondary-text" />}
        <input {...props} id={id} aria-invalid={!!error}
          aria-describedby={error || helper ? id + '-hint' : undefined}
          className={`min-h-10 min-w-0 w-full rounded-md border bg-surface px-3 py-2 placeholder:text-secondary-text
            disabled:bg-background disabled:text-secondary-text ${Leading ? 'pl-10' : ''} ${Trailing || action ? 'pr-10' : ''}
            ${error ? 'border-error' : 'border-secondary-text'}`} />
        {action}
        {Trailing && <Trailing aria-hidden size={18} className="pointer-events-none absolute top-3 right-3 text-secondary-text" />}
      </div>
      {(error || helper) && <p id={id + '-hint'} className={`body-sm ${error ? 'text-error' : 'text-secondary-text'}`}>{error || helper}</p>}
    </div>
  )
}
