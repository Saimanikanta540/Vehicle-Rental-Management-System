import { EmptyState } from './Loading'

export default function Table({ caption, columns, rows, empty = 'No entries' }) {
  return (
    <div role="region" aria-label={caption} tabIndex={0} className="panel overflow-x-auto">
      <table className="w-full text-left whitespace-nowrap tabular-nums">
        <caption className="sr-only">{caption}</caption>
        <thead className="label-md bg-background text-secondary-text">
          <tr>{columns.map(column => (
            <th key={column.key} scope="col" className={`px-4 py-3 ${column.numeric ? 'text-right' : ''}`}>
              {column.label}
            </th>
          ))}</tr>
        </thead>
        <tbody>
          {rows.map(row => (
            <tr className="border-t border-border" key={row.id}>
              {columns.map(column => (
                <td key={column.key} className={`px-4 py-3 ${column.numeric ? 'text-right' : ''}`}>
                  {row[column.key]}
                </td>
              ))}
            </tr>
          ))}
          {!rows.length && <tr><td colSpan={columns.length}><EmptyState>{empty}</EmptyState></td></tr>}
        </tbody>
      </table>
    </div>
  )
}
