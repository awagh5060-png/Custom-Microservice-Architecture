import { useState } from 'react'
import { api } from './api.js'
import { ErrorNote, Field, useAction, useLoad } from './ui.jsx'

export default function Organization() {
  const { data, error, reload } = useLoad(() => api('/api/tenant/organization'), [])

  return (
    <>
      <div className="heading"><h1>Organization</h1></div>
      <ErrorNote message={error} />
      {data && <NameForm key={data.updatedAt} organization={data} onSaved={reload} />}
    </>
  )
}

function NameForm({ organization, onSaved }) {
  const [name, setName] = useState(organization.name)
  const { run, error, busy } = useAction()

  const submit = (event) => {
    event.preventDefault()
    run(async () => {
      await api('/api/tenant/organization', { method: 'PUT', body: { name } })
      await onSaved()
    })
  }

  return (
    <form className="panel" onSubmit={submit}>
      <div className="grid">
        <Field label="Name" value={name} onChange={(e) => setName(e.target.value)} maxLength={100} required />
        <Field label="Path prefix" value={`/${organization.slug}/`} disabled hint="Only a platform admin can change this." />
      </div>
      <ErrorNote message={error} />
      <div className="actions"><button disabled={busy}>Save name</button></div>
    </form>
  )
}
