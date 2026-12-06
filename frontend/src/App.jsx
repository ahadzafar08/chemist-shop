import { useEffect, useState } from 'react'
import MedicineCatalog from './MedicineCatalog'
import PurchaseManager from './PurchaseManager'
import BatchInventory from './BatchInventory'
import BillingManager from './BillingManager'
import './App.css'

function App() {
  const [health, setHealth] = useState({ status: 'not-checked' })
  const [account, setAccount] = useState({ status: 'checking' })
  const [csrfToken, setCsrfToken] = useState('')
  const [accessMessage, setAccessMessage] = useState('')
  const [batchRefresh, setBatchRefresh] = useState(0)

  useEffect(() => {
    let active = true

    async function refreshAccount() {
      try {
        const response = await fetch('/api/me', { credentials: 'same-origin' })
        if (!active) return

        if (response.status === 401) {
          setAccount({ status: 'signed-out' })
          return
        }
        if (response.status === 403) {
          setAccount({ status: 'denied' })
          return
        }
        if (!response.ok) {
          throw new Error(`Account check returned HTTP ${response.status}`)
        }

        setAccount({ status: 'signed-in', user: await response.json() })
      } catch (error) {
        if (active) {
          setAccount({
            status: 'unavailable',
            message: error instanceof Error ? error.message : 'Account check failed',
          })
        }
      }
    }

    async function loadCsrfToken() {
      try {
        const response = await fetch('/api/csrf', { credentials: 'same-origin' })
        if (!response.ok) throw new Error(`CSRF request returned HTTP ${response.status}`)
        const result = await response.json()
        if (active) setCsrfToken(result.token)
      } catch (error) {
        if (active) {
          setAccount({
            status: 'unavailable',
            message: error instanceof Error ? error.message : 'Security token could not be loaded',
          })
        }
      }
    }

    refreshAccount()
    loadCsrfToken()
    const timer = window.setInterval(refreshAccount, 2000)

    return () => {
      active = false
      window.clearInterval(timer)
    }
  }, [])

  async function checkBackend() {
    setHealth({ status: 'checking' })

    try {
      const response = await fetch('/api/health')
      if (!response.ok) throw new Error(`Backend returned HTTP ${response.status}`)

      const result = await response.json()
      if (result.status !== 'UP') throw new Error('Backend returned an unexpected health status')

      setHealth({ status: 'up' })
    } catch (error) {
      setHealth({
        status: 'down',
        message: error instanceof Error ? error.message : 'Unknown request error',
      })
    }
  }

  async function checkOwnerAccess() {
    setAccessMessage('')
    const response = await fetch('/api/owner/access', { credentials: 'same-origin' })
    setAccessMessage(response.status === 403
      ? 'Access denied: this account does not have the OWNER role.'
      : response.ok
        ? 'Owner access is allowed.'
        : `Owner access check returned HTTP ${response.status}.`)
  }

  function signOut() {
    if (!csrfToken) {
      setAccessMessage('Sign-out is unavailable until the security token has loaded.')
      return
    }

    const form = document.createElement('form')
    form.method = 'POST'
    form.action = '/logout'
    const token = document.createElement('input')
    token.type = 'hidden'
    token.name = '_csrf'
    token.value = csrfToken
    form.append(token)
    document.body.append(form)
    form.submit()
  }

  const healthMessage = {
    'not-checked': 'Not checked yet',
    checking: 'Checking backend…',
    up: 'Backend is responding',
    down: health.message,
  }[health.status]

  return (
    <main className="workspace">
      <header className="topbar">
        <div className="brand-mark" aria-hidden="true">C</div>
        <div>
          <p className="eyebrow">LOCAL WORKSPACE</p>
          <h1>Chemist Shop</h1>
        </div>
        <span className="local-badge">Offline-ready setup</span>
      </header>

      <section className="welcome">
        <p className="eyebrow">OWNER AND STAFF ACCESS</p>
        <h2>Sign in to your local shop workspace.</h2>
        <p className="welcome-copy">
          Authentication is handled by the local Keycloak service. The browser
          receives only an application session cookie; tokens stay on the backend.
        </p>
      </section>

      <section className="checks" aria-label="Local services and account">
        <article className="check-card">
          <div className="card-heading">
            <span className="service-icon" aria-hidden="true">ID</span>
            <div>
              <p className="eyebrow">SHOP ACCOUNT</p>
              <h3>Your access</h3>
            </div>
          </div>
          {account.status === 'checking' && <p className="service-description" role="status">Checking your sign-in…</p>}
          {account.status === 'signed-out' && (
            <>
              <p className="service-description">Sign in with your shop username and password.</p>
              <a className="check-button" href="/oauth2/authorization/keycloak">Sign in</a>
            </>
          )}
          {account.status === 'signed-in' && (
            <>
              <p className="service-description">
                Signed in as <strong>{account.user.username}</strong>
                <span className="role-badge">{account.user.role}</span>
              </p>
              <div className="account-actions">
                <button type="button" className="check-button" onClick={checkOwnerAccess}>Check owner access</button>
                <button type="button" className="secondary-button" onClick={signOut}>Sign out</button>
              </div>
            </>
          )}
          {account.status === 'denied' && (
            <p className="error-message" role="alert">Access denied: your account is missing a valid shop role or shop ID.</p>
          )}
          {account.status === 'unavailable' && (
            <p className="error-message" role="alert">{account.message}</p>
          )}
          {accessMessage && <p className="access-message" role="status">{accessMessage}</p>}
        </article>

        <article className="check-card">
          <div className="card-heading">
            <span className="service-icon" aria-hidden="true">API</span>
            <div>
              <p className="eyebrow">SPRING BOOT WEBFLUX</p>
              <h3>Backend</h3>
            </div>
          </div>
          <p className={`service-status status-${health.status}`} role="status">
            <span className="status-dot" aria-hidden="true" />
            {healthMessage}
          </p>
          <button
            type="button"
            className="check-button"
            onClick={checkBackend}
            disabled={health.status === 'checking'}
          >
            {health.status === 'checking' ? 'Checking…' : 'Check backend'}
          </button>
        </article>
      </section>

      {account.status === 'signed-in' && <MedicineCatalog csrfToken={csrfToken} />}
      {account.status === 'signed-in' && <BatchInventory refreshKey={batchRefresh} />}
      {account.status === 'signed-in' && (
        <BillingManager
          csrfToken={csrfToken}
          role={account.user.role}
          onStockChanged={() => setBatchRefresh((current) => current + 1)}
        />
      )}
      {account.status === 'signed-in' && account.user.role === 'OWNER' && (
        <PurchaseManager
          csrfToken={csrfToken}
          onStockChanged={() => setBatchRefresh((current) => current + 1)}
        />
      )}

      <footer className="footer">
        <span>Built for local use</span>
        <span className="footer-dot" aria-hidden="true" />
        <span>No external assets required</span>
      </footer>
    </main>
  )
}

export default App
