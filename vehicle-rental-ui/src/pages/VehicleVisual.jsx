export default function VehicleVisual({ registration, hero = false }) {
  return (
    <div className={hero ? 'aspect-[16/10] overflow-hidden rounded-lg border border-border bg-background'
      : 'flex h-full flex-col bg-background'}>
      <div className={hero ? undefined : 'flex flex-1 items-center'}>
      <svg aria-hidden="true" viewBox="0 0 680 425" className="w-full text-secondary-text" fill="none">
        <path fill="currentColor" opacity=".055" d="M0 0H680V425H0z"/>
        <path fill="currentColor" opacity=".08" d="M0 0H210L60 225H0zM235 0H680V225H85z"/>
        <path stroke="currentColor" opacity=".25" d="M0 225H680M0 333H680M420 0V225M596 0V225"/>
        <ellipse cx="337" cy="327" rx="282" ry="11" fill="currentColor" opacity=".15"/>
        <g stroke="currentColor" strokeWidth="2" strokeLinejoin="round">
          <path fill="var(--surface-elevated)" d="M70 294L68 270L80 258L88 206L80 194L137 166Q158 156 338 163Q377 166 466 217L561 234Q591 238 601 254L615 295L602 308L559 310A54 54 0 0 0 453 310H226A54 54 0 0 0 120 309L80 304Z"/>
          <path fill="currentColor" opacity=".8" d="M109 201L150 177L217 174L197 214L128 211ZM214 214L234 174H306L308 215ZM326 215L322 174Q356 171 438 217Z"/>
          <path d="M207 223L202 241M315 221V290H239M444 224L455 239L442 290H317M221 233H241M334 233H354M88 226L111 230L124 242H85M597 252L533 244L557 259L601 263M574 291H607"/>
          {[173, 506].map(x => <g key={x} transform={'translate(' + x + ' 287)'}>
            <circle r="42" fill="var(--surface)"/><circle r="32" strokeWidth="6"/>
            <circle r="8"/>{Array.from({ length: 10 }, (_, i) =>
              <path key={i} transform={'rotate(' + i * 36 + ')'} d="M0 8L5 29"/>)}
          </g>)}
        </g>
      </svg>
      </div>
      {!hero && <div className="max-w-xl space-y-3 p-12 pt-6">
        <p className="display-md">{registration ? 'Transparent self-drive rentals' : 'Self-drive rentals'}</p>
        <p className="body-lg text-secondary-text">{registration
          ? 'Create a customer account to reserve vehicles with clear daily INR rates and manage upcoming trips.'
          : 'Sign in to manage active reservations, view pickup details, and complete bookings in INR.'}</p>
      </div>}
    </div>
  )
}
