import { useState } from 'react'
import { api } from './api.js'
import { ErrorNote, Field, useAction } from './ui.jsx'

export default function Login({ notice, onSignedIn }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const { run, error, busy } = useAction()

  const submit = (event) => {
    event.preventDefault()
    run(async () => {
      const result = await api('/api/auth/login', { method: 'POST', body: { username, password } })
      if (result.role !== 'TENANT_ADMIN' && result.role !== 'PLATFORM_ADMIN') {
        throw new Error('This account is for a service and cannot use the console.')
      }
      onSignedIn({
        token: result.token,
        role: result.role,
        username,
        expiresAt: Date.now() + result.expiresInSeconds * 1000,
      })
    })
  }

  return (
    <div className="login">
      <div className="login-side">
        <h1>Gatekeeper</h1>
        <p>Decide which requests get through, and see what happened on each route.</p>
      </div>
      <form className="login-form" onSubmit={submit}>
        <h2>Sign in</h2>
        {notice && <p className="note">{notice}</p>}
        <Field label="Username" value={username} onChange={(e) => setUsername(e.target.value)}
          autoComplete="username" required autoFocus />
        <Field label="Password" type="password" value={password} onChange={(e) => setPassword(e.target.value)}
          autoComplete="current-password" required />
        <ErrorNote message={error} />
        <button disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button>
      </form>
    </div>
  )
}
