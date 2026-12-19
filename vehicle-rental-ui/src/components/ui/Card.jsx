export default function Card({ header, children, footer, elevated = false }) {
  return (
    <section className={`panel min-w-0 space-y-4 p-5 md:p-6 ${elevated ? 'raised' : ''}`}>
      {header && <header>{header}</header>}
      {children}
      {footer && <footer className="border-t border-border pt-4">{footer}</footer>}
    </section>
  )
}
