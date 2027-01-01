import { useEffect, useState } from 'react'
import { loadSession, saveSession, setSignedOutHandler } from './api.js'
import Login from './Login.jsx'
import Platform from './Platform.jsx'
import RoutesPage from './RoutesPage.jsx'
import Usage from './Usage.jsx'
import History from './History.jsx'
import Organization from './Organization.jsx'

const TENANT_PAGES = { Routes: RoutesPage, Usage, History, Organization }

export default function App() {
  const [session, setSession] = useState(loadSession)
  const [page, setPage] = useState('Routes')
  const [notice, setNotice] = useState('')

  const signOut = (message = '') => {
    saveSession(null)
    setSession(null)
    setPage('Routes')
    setNotice(message)
  }

  useEffect(() => {
    setSignedOutHandler(() => signOut('Your session has ended. Sign in again.'))
  }, [])

  // sign out when the token runs out, even if nothing is clicked
  useEffect(() => {
    if (!session) return
    const timer = setTimeout(() => signOut('Your session has ended. Sign in again.'), session.expiresAt - Date.now())
    return () => clearTimeout(timer)
  }, [session])

  if (!session) {
    return <Login notice={notice} onSignedIn={(next) => { saveSession(next); setSession(next); setNotice('') }} />
  }

  const tenant = session.role === 'TENANT_ADMIN'
  const Page = tenant ? TENANT_PAGES[page] : Platform

  return (
    <>
      <header className="bar">
        <strong className="brand">Gatekeeper</strong>
        <nav>
          {(tenant ? Object.keys(TENANT_PAGES) : ['Organizations']).map((name) => (
            <button
              key={name}
              className="tab"
              aria-current={!tenant || page === name ? 'page' : undefined}
              onClick={() => setPage(name)}
            >
              {name}
            </button>
          ))}
        </nav>
        <span className="who">{session.username}</span>
        <button className="quiet" onClick={() => signOut()}>Sign out</button>
      </header>
      <main>
        <Page />
      </main>
    </>
  )
}
