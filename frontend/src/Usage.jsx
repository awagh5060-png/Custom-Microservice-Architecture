import { useState } from 'react'
import { api } from './api.js'
import { ErrorNote, formatTime, useLoad } from './ui.jsx'

const RANGES = { 'Last hour': 1, 'Last 24 hours': 24, 'Last 7 days': 24 * 7, 'Last 30 days': 24 * 30 }
const number = new Intl.NumberFormat()

export default function Usage() {
  const [range, setRange] = useState('Last 24 hours')

  const { data, error, loading, reload } = useLoad(async () => {
    const to = new Date()
    const from = new Date(to.getTime() - RANGES[range] * 3600_000)
    const [usage, routes] = await Promise.all([
      api(`/api/analytics/usage?from=${from.toISOString()}&to=${to.toISOString()}`),
      api('/api/tenant/routes'),
    ])
    const names = Object.fromEntries(routes.map((route) => [route.routeId, route.name]))
    return { ...usage, routes: usage.routes.map((row) => ({ ...row, name: names[row.routeId] })) }
  }, [range])

  const rows = [...(data?.routes ?? [])].sort((a, b) => b.totalRequests - a.totalRequests)
  const max = rows[0]?.totalRequests ?? 0
  const total = rows.reduce((sum, row) => sum + row.totalRequests, 0)
  const errors = rows.reduce((sum, row) => sum + row.errorCount, 0)

  return (
    <>
      <div className="heading">
        <h1>Usage</h1>
        <select aria-label="Time range" value={range} onChange={(e) => setRange(e.target.value)}>
          {Object.keys(RANGES).map((name) => <option key={name}>{name}</option>)}
        </select>
        <button className="quiet" onClick={reload} disabled={loading}>Refresh</button>
      </div>
      <ErrorNote message={error} />
      {loading && !data && <p className="empty">Loading…</p>}
      {data && rows.length === 0 && (
        <p className="empty">No requests in this time range. Send one through the gateway, then refresh.</p>
      )}

      {rows.length > 0 && (
        <>
          <p className="summary">
            {number.format(total)} requests, {number.format(errors)} with errors ({((errors / total) * 100).toFixed(1)}%),
            from {formatTime(data.from)} to {formatTime(data.to)}.
          </p>
          <ul className="legend">
            <li><i className="swatch ok" />Succeeded</li>
            <li><i className="swatch bad" />Errors (status 400 and above)</li>
          </ul>
          <div className="scroll">
            <table>
              <thead>
                <tr>
                  <th>Route</th>
                  <th className="plot">Requests</th>
                  <th className="num">Total</th>
                  <th className="num">Errors</th>
                  <th className="num">Average time</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={row.routeId}>
                    <td>{row.name ?? row.routeId}{!row.name && <small> (deleted)</small>}</td>
                    <td className="plot">
                      <div className="track" aria-hidden="true">
                        <span className="ok" style={{ width: `${((row.totalRequests - row.errorCount) / max) * 100}%` }} />
                        <span className="bad" style={{ width: `${(row.errorCount / max) * 100}%` }} />
                      </div>
                    </td>
                    <td className="num">{number.format(row.totalRequests)}</td>
                    <td className="num">{number.format(row.errorCount)}</td>
                    <td className="num">{number.format(Math.round(row.averageDurationMs))} ms</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </>
  )
}
