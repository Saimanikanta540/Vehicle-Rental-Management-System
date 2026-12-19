import { useId } from 'react'

export default function Tabs({ label, items, value, onChange, segmented = false }) {
  const id = useId()

  function navigate(event) {
    const tabs = [...event.currentTarget.querySelectorAll('button:enabled')]
    const current = tabs.indexOf(event.target)
    const next = {
      ArrowRight: (current + 1) % tabs.length,
      ArrowLeft: (current - 1 + tabs.length) % tabs.length,
      Home: 0,
      End: tabs.length - 1,
    }[event.key]
    if (next === undefined) return
    event.preventDefault()
    tabs[next].focus()
    tabs[next].click()
  }

  return (
    <div>
      <div role="tablist" aria-label={label} onKeyDown={navigate}
        className={`flex overflow-x-auto border-border ${segmented ? 'w-fit max-w-full gap-2 rounded-lg border bg-background p-1' : 'gap-6 border-b'}`}>
        {items.map(({ key, title, icon: Icon, disabled }) => (
          <button type="button" role="tab" key={key} id={id + key} aria-controls={id + '-panel-' + key}
            aria-selected={key === value} tabIndex={key === value ? 0 : -1} disabled={disabled}
            onClick={() => onChange(key)}
            className={`label-lg flex min-h-10 items-center gap-2 whitespace-nowrap text-secondary-text
              focus-visible:outline-offset-[-3px] aria-selected:text-primary aria-selected:font-semibold disabled:opacity-60
              ${segmented ? 'rounded-md px-3 aria-selected:bg-surface-elevated' : 'border-b-2 border-transparent aria-selected:border-primary'}`}>
            {Icon && <Icon size={16} aria-hidden />}{title}
          </button>
        ))}
      </div>
      {items.map(({ key, content }) => (
        <div role="tabpanel" key={key} tabIndex={0} hidden={key !== value}
          id={id + '-panel-' + key} aria-labelledby={id + key} className="mt-4">
          {content}
        </div>
      ))}
    </div>
  )
}
