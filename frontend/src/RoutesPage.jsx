import { useState } from 'react'
import { api } from './api.js'
import { ErrorNote, formatTime, useAction, useLoad } from './ui.jsx'
import RouteForm from './RouteForm.jsx'

export default function RoutesPage() {
  const { data, error, loading, reload } = useLoad(async () => {
    const [organization, routes] = await Promise.all([api('/api/tenant/organization'), api('/api/tenant/routes')])
    return { organization, routes: routes.sort((a, b) => a.pathPattern.localeCompare(b.pathPattern)) }
  }, [])
  const action = useAction()
  const [editing, setEditing] = useState(null) // 'new' or a route
  const [history, setHistory] = useState(null) // routeId

  const toggle = (route) =>
    action.run(async () => {
      await api(`/api/tenant/routes/${route.id}/status`, { method: 'PATCH', body: { active: !route.active } })
      await reload()
    })

  const remove = (route) => {
    if (!window.confirm(`Delete the route ${route.name}? Requests to ${route.pathPattern} will stop working.`)) return
    action.run(async () => {
      await api(`/api/tenant/routes/${route.id}`, { method: 'DELETE' })
      setEditing(null)
      await reload()
    })
  }

  return (
    <>
      <div className="heading">
        <h1>Routes</h1>
        {data && <button onClick={() => setEditing('new')}>Add route</button>}
      </div>
      <ErrorNote message={error || action.error} />

      {editing && data && (
        <RouteForm
          key={editing === 'new' ? 'new' : editing.id}
          route={editing === 'new' ? null : editing}
          slug={data.organization.slug}
          onClose={() => setEditing(null)}
          onSaved={() => { setEditing(null); reload() }}
        />
      )}

      {loading && !data && <p className="empty">Loading…</p>}
      {data?.routes.length === 0 && (
        <p className="empty">
          No routes yet. Add one to send requests under <code>/{data.organization.slug}/</code> to your server.
        </p>
      )}

      <ul className="lanes">
        {data?.routes.map((route) => (
          <li key={route.id} className={route.active ? 'lane open' : 'lane'}>
            <div className="lane-head">
              <h2>{route.name}</h2>
              <span className={`state ${route.active ? 'active' : ''}`}>{route.active ? 'open' : 'closed'}</span>
              <div className="actions">
                <button className="quiet" disabled={action.busy} onClick={() => toggle(route)}>
                  {route.active ? 'Close' : 'Open'}
                </button>
                <button className="quiet" onClick={() => setEditing(route)}>Edit</button>
                <button className="quiet" onClick={() => setHistory(history === route.routeId ? null : route.routeId)}>
                  {history === route.routeId ? 'Hide versions' : 'Versions'}
                </button>
                <button className="quiet danger" disabled={action.busy} onClick={() => remove(route)}>Delete</button>
              </div>
            </div>

            <div className="wire">
              <code>{route.pathPattern}</code>
              <span className="gate" role="img" aria-label={route.active ? 'forwards to' : 'does not forward to'} />
              <code>{route.targetBaseUrl}{route.targetPathPrefix}</code>
            </div>

            <dl className="facts">
              <div><dt>Methods</dt><dd>{[...route.allowedMethods].sort().join(', ')}</dd></div>
              <div><dt>Limit</dt><dd>{route.requestsPerMinute ? `${route.requestsPerMinute} a minute per client` : 'None'}</dd></div>
              <div><dt>Timeout</dt><dd>{route.responseTimeoutMs} ms</dd></div>
              <div><dt>Duplicate POST protection</dt><dd>{route.idempotencyEnabled ? 'On' : 'Off'}</dd></div>
              <div><dt>Header rules</dt><dd>{route.headerRules.length}</dd></div>
              <div><dt>Version</dt><dd>{route.configurationVersion}</dd></div>
            </dl>

            {history === route.routeId && (
              <Versions key={route.configurationVersion} routeId={route.routeId} />
            )}
          </li>
        ))}
      </ul>
    </>
  )
}

function Versions({ routeId }) {
  const { data, error, loading } = useLoad(
    () => api(`/api/tenant/route-versions/${encodeURIComponent(routeId)}`),
    [routeId],
  )

  if (loading) return <p>Loading…</p>
  return (
    <>
      <ErrorNote message={error} />
      <ol className="versions">
        {data?.map((version) => (
          <li key={version.id}>
            <details>
              <summary>
                Version {version.versionNumber}, {version.changeType.toLowerCase()}, {formatTime(version.createdAt)}
              </summary>
              <pre>{JSON.stringify(JSON.parse(version.configurationSnapshot), null, 2)}</pre>
            </details>
          </li>
        ))}
      </ol>
    </>
  )
}
