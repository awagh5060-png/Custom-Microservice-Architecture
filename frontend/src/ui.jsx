import { useCallback, useEffect, useRef, useState } from 'react'

// Loads data and reloads it on demand. A slow answer to an older request is ignored.
export function useLoad(loader, deps) {
  const [state, setState] = useState({ data: null, error: '', loading: true })
  const latest = useRef(0)

  const reload = useCallback(async () => {
    const id = ++latest.current
    setState((s) => ({ ...s, error: '', loading: true }))
    try {
      const data = await loader()
      if (id === latest.current) setState({ data, error: '', loading: false })
    } catch (error) {
      if (id === latest.current) setState({ data: null, error: error.message, loading: false })
    }
  }, deps) // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    reload()
  }, [reload])

  return { ...state, reload }
}

// Runs a change and keeps the message if it fails.
export function useAction() {
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const run = async (action) => {
    setBusy(true)
    setError('')
    try {
      await action()
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  return { run, error, busy }
}

export function ErrorNote({ message }) {
  return message ? <p className="error" role="alert">{message}</p> : null
}

export function Field({ label, hint, ...input }) {
  return (
    <label className="field">
      <span>{label}</span>
      <input {...input} />
      {hint && <small>{hint}</small>}
    </label>
  )
}

export const formatTime = (value) => (value ? new Date(value).toLocaleString() : '')
