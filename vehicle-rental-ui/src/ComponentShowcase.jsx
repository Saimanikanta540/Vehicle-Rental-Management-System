import { useState } from 'react'
import { ArrowRight, Check, CircleHelp, Mail, Search, Square, Type } from 'lucide-react'
import ThemeToggle from './components/ui/ThemeToggle'
import Alert from './components/ui/Alert'
import { Badge, StatusBadge } from './components/ui/Badge'
import Button from './components/ui/Button'
import Card from './components/ui/Card'
import InputField from './components/ui/InputField'
import Modal from './components/ui/Modal'
import Table from './components/ui/Table'
import Tabs from './components/ui/Tabs'
import { LoadingSpinner, Skeleton } from './components/ui/Loading'

const palette = ['primary', 'primary-tint', 'background', 'surface', 'surface-elevated',
  'border', 'secondary-text', 'on-background', 'success', 'warning', 'error']
const typography = ['display-lg', 'display-md', 'headline-lg', 'headline-md', 'title-lg', 'title-md',
  'body-lg', 'body-md', 'body-sm', 'label-lg', 'label-md', 'label-sm']
const statuses = ['PENDING_PAYMENT', 'CONFIRMED', 'PICKED_UP', 'RETURNED', 'CANCELLED', 'EXPIRED',
  'AVAILABLE', 'MAINTENANCE', 'RETIRED', 'PROCESSING', 'SUCCESSFUL', 'FAILED', 'REFUNDED']
const columns = [
  { key: 'name', label: 'Component' }, { key: 'style', label: 'Treatment' },
  { key: 'radius', label: 'Radius (px)', numeric: true },
]
const examples = [
  { id: 'badge', name: 'Badge', style: 'Compact', radius: 4 },
  { id: 'button', name: 'Button', style: 'Standard', radius: 6 },
  { id: 'card', name: 'Card', style: 'Panel', radius: 8 },
]

function Foundations() {
  const [tab, setTab] = useState('type')
  return (
    <Card>
      <Tabs label="Foundations" segmented value={tab} onChange={setTab} items={[
        { key: 'type', title: 'Typography', icon: Type, content:
          <div className="grid gap-4 lg:grid-cols-2">
            {typography.map(style => (
              <p key={style} className={style}>
                {style[0].toUpperCase() + style.slice(1).replace('-lg', ' large').replace('-md', ' medium').replace('-sm', ' small')}
              </p>
            ))}
          </div> },
        { key: 'color', title: 'Colors', icon: Square, content:
          <ul className="grid gap-4 sm:grid-cols-3 lg:grid-cols-4">
            {palette.map(color => (
              <li key={color} className="flex items-center gap-3">
                <span className="size-10 rounded-md border border-border" style={{ background: 'var(--' + color + ')' }} />
                {color}
              </li>
            ))}
          </ul> },
      ]} />
    </Card>
  )
}

function Actions() {
  const [dialog, setDialog] = useState(null)
  const confirm = dialog === 'confirm'
  const close = () => setDialog(null)
  return (
    <Card header={<h2 className="title-lg">Buttons and dialogs</h2>}
      footer={<div className="flex items-center gap-4"><LoadingSpinner /><Skeleton /></div>}>
      <div className="flex flex-wrap gap-3">
        <Button onClick={() => setDialog('standard')}>Open dialog</Button>
        <Button variant="secondary" icon={ArrowRight} onClick={() => setDialog('standard')}>Preview</Button>
        <Button variant="secondary" icon={CircleHelp} aria-label="Show help" onClick={() => setDialog('standard')} />
        <Button variant="destructive" onClick={() => setDialog('confirm')}>Discard example</Button>
        <Button variant="tertiary" onClick={() => setDialog('standard')}>Learn more</Button>
        <Button disabled>Disabled</Button>
        <Button loading>Saving</Button>
      </div>
      <Modal open={!!dialog} onClose={close} confirmation={confirm}
        title={confirm ? 'Discard example?' : 'Dialog preview'}
        description={confirm ? 'This demonstration makes no changes.' : 'Try Tab to move focus or Escape to close.'}
        footer={<>
          <Button variant="secondary" onClick={close}>Cancel</Button>
          <Button variant={confirm ? 'destructive' : 'primary'} onClick={close}>{confirm ? 'Discard' : 'Done'}</Button>
        </>}>
        {!confirm && <InputField label="Example text" />}
      </Modal>
    </Card>
  )
}

export default function ComponentShowcase() {
  const [table, setTable] = useState('rows')
  return (
    <main className="mx-auto max-w-[1344px] space-y-6 px-4 py-6 md:px-8 md:py-10">
      <header className="flex items-center justify-between border-b border-border pb-5">
        <span className="headline-md tracking-tight">MOTOR</span>
        <ThemeToggle />
      </header>
      <div className="space-y-2 py-4">
        <h1 className="display-lg">Design system</h1>
        <p className="body-lg text-secondary-text">Component showcase · Demonstration only</p>
      </div>
      <Foundations />
      <div className="grid gap-6 lg:grid-cols-2">
        <Actions />
        <Card header={<h2 className="title-lg">Badges and statuses</h2>}>
          <div className="flex flex-wrap gap-2">
            {statuses.map(status => <StatusBadge status={status} key={status} />)}
            <Badge tone="info">12</Badge>
          </div>
        </Card>
        <Card header={<h2 className="title-lg">Input fields</h2>}>
          <InputField label="Search" leading={Search} helper="Enter example text" />
          <InputField label="Email" type="email" required leading={Mail} error="Enter a valid email address." />
          <InputField label="Read-only" readOnly value="MOTOR" trailing={Check} />
          <InputField label="Disabled" disabled value="Unavailable" />
        </Card>
        <Card elevated header={<h2 className="title-lg">Alerts on an elevated surface</h2>}>
          <Alert>Information for this preview.</Alert>
          <Alert tone="success">Example validated.</Alert>
          <Alert tone="warning">Review the example before continuing.</Alert>
          <Alert tone="error" title="Invalid booking transition">Only a picked-up booking can be returned.</Alert>
        </Card>
      </div>
      <Card header={<h2 className="title-lg">Table states</h2>}>
        <Tabs label="Table states" value={table} onChange={setTable} items={[
          { key: 'rows', title: 'Examples', content: <Table caption="Corner radii" columns={columns} rows={examples} /> },
          { key: 'empty', title: 'Empty', content: <Table caption="Empty example" columns={columns} rows={[]} /> },
          { key: 'disabled', title: 'Disabled', disabled: true },
        ]} />
      </Card>
    </main>
  )
}
