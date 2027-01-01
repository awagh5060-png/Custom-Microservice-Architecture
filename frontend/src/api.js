const KEY = 'gatekeeper.session'
let onSignedOut = () => {}

export function loadSession() {
  const session = JSON.parse(sessionStorage.getItem(KEY) || 'null')
  return session && session.expiresAt > Date.now() ? session : null
}

export function saveSession(session) {
  if (session) sessionStorage.setItem(KEY, JSON.stringify(session))
  else sessionStorage.removeItem(KEY)
}

export function setSignedOutHandler(handler) {
  onSignedOut = handler
}

export async function api(path, { method = 'GET', body } = {}) {
  const login = path === '/api/auth/login'
  const headers = {}
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (!login) {
    const session = loadSession()
    if (!session) {
      onSignedOut()
      throw new Error('Your session has ended. Sign in again.')
    }
    headers.Authorization = `Bearer ${session.token}`
  }

  let response
  try {
    response = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) })
  } catch {
    throw new Error('Could not reach the server. Check that the services are running.')
  }

  const text = await response.text()
  let data = null
  try {
    data = text ? JSON.parse(text) : null
  } catch {
    // not JSON, for example a proxy error page
  }
  if (response.ok) return data

  const analytics = path.startsWith('/api/analytics')
  // Analytics can reject a good token when its JWT_SECRET differs, so it must not sign the user out.
  if (response.status === 401 && !login && !analytics) onSignedOut()

  const fields = data?.errors ? Object.entries(data.errors).map(([field, message]) => `${field} ${message}`) : []
  let message = fields.length ? fields.join('. ') : data?.message
  if (!message && response.status === 401 && analytics) {
    message = 'Analytics rejected your sign-in. Start it with the same JWT_SECRET as API management.'
  }
  const error = new Error(message || `The request failed (status ${response.status}). Check that the service is running.`)
  error.status = response.status
  throw error
}
