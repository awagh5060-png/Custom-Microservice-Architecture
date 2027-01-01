import { api } from './api.js'
import { ErrorNote, formatTime, useLoad } from './ui.jsx'

export default function History() {
  const { data, error, loading, reload } = useLoad(() => api('/api/tenant/audit-records'), [])

  return (
    <>
      <div className="heading">
        <h1>History</h1>
        <button className="quiet" onClick={reload} disabled={loading}>Refresh</button>
      </div>
      <ErrorNote message={error} />
      {loading && !data && <p className="empty">Loading…</p>}
      {data?.length === 0 && <p className="empty">No changes recorded yet.</p>}
      {data?.length > 0 && (
        <div className="scroll">
          <table>
            <thead>
              <tr><th>When</th><th>Who</th><th>Action</th><th>Item</th><th>Result</th><th>Details</th></tr>
            </thead>
            <tbody>
              {data.map((record) => (
                <tr key={record.id}>
                  <td>{formatTime(record.createdAt)}</td>
                  <td>{record.actor}</td>
                  <td>{record.action.replaceAll('_', ' ').toLowerCase()}</td>
                  <td>{record.resourceId}</td>
                  <td>{record.result?.toLowerCase()}</td>
                  <td>{record.details}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}
