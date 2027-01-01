import { useState } from 'react'
import { api } from './api.js'
import { ErrorNote, Field, useAction, useLoad } from './ui.jsx'

const BASE = '/api/platform/organizations'
const NEXT_STATUS = {
  PENDING: ['ACTIVE', 'Activate'],
  ACTIVE: ['SUSPENDED', 'Suspend'],
  SUSPENDED: ['ACTIVE', 'Reactivate'],
}

export default function Platform() {
  const { data, error, loading, reload } = useLoad(() => api(BASE), [])
  const action = useAction()
  const [open, setOpen] = useState(null) // { type: 'new' | 'edit' | 'admin', organization }

  const setStatus = (organization, status) =>
    action.run(async () => {
      await api(`${BASE}/${organization.id}/status`, { method: 'PATCH', body: { status } })
      await reload()
    })

  const remove = (organization) => {
    if (!window.confirm(`Delete ${organization.name}? Its routes stop working, and this cannot be undone here.`)) return
    action.run(async () => {
      await api(`${BASE}/${organization.id}`, { method: 'DELETE' })
      setOpen(null)
      await reload()
    })
  }

  return (
    <>
      <div className="heading">
        <h1>Organizations</h1>
        <button onClick={() => setOpen({ type: 'new' })}>Add organization</button>
      </div>
      <ErrorNote message={error || action.error} />

      {open && open.type !== 'admin' && (
        <OrganizationForm
          key={open.organization?.id ?? 'new'}
          organization={open.organization}
          onClose={() => setOpen(null)}
          onSaved={() => { setOpen(null); reload() }}
        />
      )}
      {open?.type === 'admin' && (
        <TenantAdmin key={open.organization.id} organization={open.organization} onClose={() => setOpen(null)} />
      )}

      {loading && !data && <p className="empty">Loading…</p>}
      {data?.length === 0 && (
        <p className="empty">No organizations yet. Add one, activate it, then give it a tenant admin.</p>
      )}
      {data?.length > 0 && (
        <div className="scroll">
          <table>
            <thead>
              <tr><th>Name</th><th>Path prefix</th><th>Status</th><th><span className="hidden">Actions</span></th></tr>
            </thead>
            <tbody>
              {data.map((organization) => {
                const [status, label] = NEXT_STATUS[organization.status]
                return (
                  <tr key={organization.id}>
                    <td>{organization.name}</td>
                    <td><code>/{organization.slug}/</code></td>
                    <td>
                      <span className={`state ${organization.status.toLowerCase()}`}>
                        {organization.status.toLowerCase()}
                      </span>
                    </td>
                    <td className="actions">
                      <button className="quiet" disabled={action.busy} onClick={() => setStatus(organization, status)}>{label}</button>
                      <button className="quiet" onClick={() => setOpen({ type: 'admin', organization })}>Tenant admin</button>
                      <button className="quiet" onClick={() => setOpen({ type: 'edit', organization })}>Edit</button>
                      <button className="quiet danger" disabled={action.busy} onClick={() => remove(organization)}>Delete</button>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}

function OrganizationForm({ organization, onClose, onSaved }) {
  const [name, setName] = useState(organization?.name ?? '')
  const [slug, setSlug] = useState(organization?.slug ?? '')
  const { run, error, busy } = useAction()

  const submit = (event) => {
    event.preventDefault()
    run(async () => {
      await api(organization ? `${BASE}/${organization.id}` : BASE, {
        method: organization ? 'PUT' : 'POST',
        body: { name, slug },
      })
      onSaved()
    })
  }

  return (
    <form className="panel" onSubmit={submit}>
      <h2>{organization ? `Edit ${organization.name}` : 'Add organization'}</h2>
      <div className="grid">
        <Field label="Name" value={name} onChange={(e) => setName(e.target.value)} maxLength={100} required autoFocus />
        <Field label="Slug" value={slug} onChange={(e) => setSlug(e.target.value)} maxLength={100}
          pattern="[A-Za-z0-9_\-]+" required hint="The first part of every route path. Letters, digits, - and _." />
      </div>
      <ErrorNote message={error} />
      <div className="actions">
        <button disabled={busy}>Save organization</button>
        <button type="button" className="quiet" onClick={onClose}>Cancel</button>
      </div>
    </form>
  )
}

function TenantAdmin({ organization, onClose }) {
  const path = `${BASE}/${organization.id}/tenant-admin`
  const { data, error, loading, reload } = useLoad(
    () => api(path).catch((e) => {
      if (e.status === 404) return { missing: true }
      throw e
    }),
    [path],
  )

  return (
    <section className="panel">
      <h2>Tenant admin of {organization.name}</h2>
      <ErrorNote message={error} />
      {loading && !data && <p>Loading…</p>}
      {data && <TenantAdminForm key={data.id ?? 'new'} path={path} admin={data.missing ? null : data} onChanged={reload} />}
      <button className="quiet" onClick={onClose}>Close</button>
    </section>
  )
}

function TenantAdminForm({ path, admin, onChanged }) {
  const [username, setUsername] = useState(admin?.username ?? '')
  const [password, setPassword] = useState('')
  const [saved, setSaved] = useState(false)
  const { run, error, busy } = useAction()

  const submit = (event) => {
    event.preventDefault()
    setSaved(false)
    run(async () => {
      await api(path, { method: admin ? 'PUT' : 'POST', body: { username, password } })
      setPassword('')
      setSaved(true)
      await onChanged()
    })
  }

  const remove = () => {
    if (!window.confirm(`Delete the account ${admin.username}?`)) return
    run(async () => {
      await api(path, { method: 'DELETE' })
      await onChanged()
    })
  }

  return (
    <form onSubmit={submit}>
      <div className="grid">
        <Field label="Username" value={username} onChange={(e) => setUsername(e.target.value)} maxLength={100} required />
        <Field label={admin ? 'New password' : 'Password'} type="password" value={password} minLength={8} maxLength={72}
          onChange={(e) => setPassword(e.target.value)} autoComplete="new-password" required hint="8 to 72 characters." />
      </div>
      <ErrorNote message={error} />
      {saved && <p className="note" role="status">Tenant admin saved.</p>}
      <div className="actions">
        <button disabled={busy}>{admin ? 'Save tenant admin' : 'Create tenant admin'}</button>
        {admin && <button type="button" className="quiet danger" disabled={busy} onClick={remove}>Delete account</button>}
      </div>
    </form>
  )
}
