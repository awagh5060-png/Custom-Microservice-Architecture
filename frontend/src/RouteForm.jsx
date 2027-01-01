import { useState } from 'react'
import { api } from './api.js'
import { ErrorNote, Field, useAction } from './ui.jsx'

const METHODS = ['GET', 'HEAD', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS']

export default function RouteForm({ route, slug, onClose, onSaved }) {
  const [form, setForm] = useState(() => ({
    routeId: route?.routeId ?? '',
    name: route?.name ?? '',
    pathPattern: route?.pathPattern ?? `/${slug}/`,
    targetBaseUrl: route?.targetBaseUrl ?? 'http://localhost:9000',
    targetPathPrefix: route?.targetPathPrefix ?? '/',
    requestsPerMinute: route?.requestsPerMinute ?? '',
    responseTimeoutMs: route?.responseTimeoutMs ?? 5000,
    idempotencyEnabled: route?.idempotencyEnabled ?? false,
    active: route?.active ?? true,
  }))
  const [methods, setMethods] = useState(() => new Set(route?.allowedMethods ?? ['GET']))
  const [rules, setRules] = useState(() => (route?.headerRules ?? []).map((rule) => ({
    key: crypto.randomUUID(),
    direction: rule.direction,
    action: rule.action,
    headerName: rule.headerName,
    headerValue: rule.headerValue ?? '',
  })))
  const { run, error, busy } = useAction()

  const text = (name) => ({ value: form[name], onChange: (e) => setForm({ ...form, [name]: e.target.value }) })
  const check = (name) => ({ checked: form[name], onChange: (e) => setForm({ ...form, [name]: e.target.checked }) })
  const setRule = (key, change) => setRules(rules.map((rule) => (rule.key === key ? { ...rule, ...change } : rule)))

  const toggleMethod = (method) => {
    const next = new Set(methods)
    if (!next.delete(method)) next.add(method)
    setMethods(next)
  }

  const addRule = () => setRules([
    ...rules,
    { key: crypto.randomUUID(), direction: 'REQUEST', action: 'ADD', headerName: '', headerValue: '' },
  ])

  const submit = (event) => {
    event.preventDefault()
    run(async () => {
      if (methods.size === 0) throw new Error('Choose at least one method.')
      await api(route ? `/api/tenant/routes/${route.id}` : '/api/tenant/routes', {
        method: route ? 'PUT' : 'POST',
        body: {
          ...form,
          requestsPerMinute: form.requestsPerMinute === '' ? null : Number(form.requestsPerMinute),
          responseTimeoutMs: Number(form.responseTimeoutMs),
          allowedMethods: [...methods],
          headerRules: rules.map(({ key, ...rule }) => ({
            ...rule,
            headerValue: rule.action === 'REMOVE' ? null : rule.headerValue,
          })),
        },
      })
      onSaved()
    })
  }

  return (
    <form className="panel" onSubmit={submit}>
      <h2>{route ? `Edit ${route.name}` : 'Add route'}</h2>
      <div className="grid">
        <Field label="Name" {...text('name')} maxLength={200} required autoFocus />
        <Field label="Route ID" {...text('routeId')} maxLength={100} required disabled={!!route}
          hint={route ? 'Cannot be changed.' : 'A short name for this route, unique in your organization.'} />
        <Field label="Path pattern" {...text('pathPattern')} maxLength={500} required
          hint={`Starts with /${slug}/. End with ** to match everything below.`} />
        <Field label="Target URL" type="url" {...text('targetBaseUrl')} maxLength={1000} required />
        <Field label="Target path prefix" {...text('targetPathPrefix')} maxLength={500} required hint="Starts with /." />
        <Field label="Requests a minute" type="number" min={1} {...text('requestsPerMinute')} hint="Leave empty for no limit." />
        <Field label="Timeout in milliseconds" type="number" min={1} max={60000} {...text('responseTimeoutMs')} required />
      </div>

      <fieldset>
        <legend>Allowed methods</legend>
        {METHODS.map((method) => (
          <label key={method} className="check">
            <input type="checkbox" checked={methods.has(method)} onChange={() => toggleMethod(method)} />
            {method}
          </label>
        ))}
      </fieldset>

      <fieldset>
        <legend>Behaviour</legend>
        <label className="check"><input type="checkbox" {...check('active')} />Open for traffic</label>
        <label className="check">
          <input type="checkbox" {...check('idempotencyEnabled')} />Require an Idempotency-Key on POST
        </label>
      </fieldset>

      <fieldset>
        <legend>Header rules</legend>
        {rules.map((rule) => (
          <div key={rule.key} className="rule">
            <select aria-label="Direction" value={rule.direction} onChange={(e) => setRule(rule.key, { direction: e.target.value })}>
              <option value="REQUEST">Request</option>
              <option value="RESPONSE">Response</option>
            </select>
            <select aria-label="Action" value={rule.action} onChange={(e) => setRule(rule.key, { action: e.target.value })}>
              <option value="ADD">Add</option>
              <option value="REMOVE">Remove</option>
            </select>
            <input aria-label="Header name" placeholder="Header name" value={rule.headerName} maxLength={200} required
              onChange={(e) => setRule(rule.key, { headerName: e.target.value })} />
            <input aria-label="Header value" placeholder="Header value" maxLength={2000}
              value={rule.action === 'REMOVE' ? '' : rule.headerValue}
              disabled={rule.action === 'REMOVE'} required={rule.action === 'ADD'}
              onChange={(e) => setRule(rule.key, { headerValue: e.target.value })} />
            <button type="button" className="quiet danger" onClick={() => setRules(rules.filter((r) => r.key !== rule.key))}>
              Remove rule
            </button>
          </div>
        ))}
        <button type="button" className="quiet" onClick={addRule}>Add header rule</button>
      </fieldset>

      <ErrorNote message={error} />
      <div className="actions">
        <button disabled={busy}>Save route</button>
        <button type="button" className="quiet" onClick={onClose}>Cancel</button>
      </div>
    </form>
  )
}
