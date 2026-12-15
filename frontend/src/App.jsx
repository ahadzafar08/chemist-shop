import { useEffect, useState } from 'react'
import MedicineCatalog from './MedicineCatalog'
import PurchaseManager from './PurchaseManager'
import BatchInventory from './BatchInventory'
import BillingManager from './BillingManager'
import DataManagement from './DataManagement'
import Reports from './Reports'
import { apiError } from './apiError'
import './App.css'

async function requestHealth() {
  try {
    const response = await fetch('/api/health')
    if (!response.ok) throw await apiError(response, 'Backend health check failed.')

    const result = await response.json()
    if (result.status !== 'UP') throw new Error('Backend returned an unexpected health status')

    return { status: 'up' }
  } catch (error) {
    return {
      status: 'down',
      message: error instanceof Error ? error.message : 'Unknown request error',
    }
  }
}

function App() {
  const [health, setHealth] = useState({ status: 'checking' })
  const [account, setAccount] = useState({ status: 'checking' })
  const [csrfToken, setCsrfToken] = useState('')
  const [accessMessage, setAccessMessage] = useState('')
  const [batchRefresh, setBatchRefresh] = useState(0)
  const [activeTab, setActiveTab] = useState('billing')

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
          throw await apiError(response, 'Account check failed.')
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
        if (!response.ok) throw await apiError(response, 'Security token could not be loaded.')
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
    requestHealth().then((result) => {
      if (active) setHealth(result)
    })
    const timer = window.setInterval(refreshAccount, 2000)

    return () => {
      active = false
      window.clearInterval(timer)
    }
  }, [])

  async function checkBackend() {
    setHealth({ status: 'checking' })
    setHealth(await requestHealth())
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
    checking: 'Checking backend…',
    up: 'Backend is responding. Click to check again.',
    down: `${health.message}. Click to check again.`,
  }[health.status]
  const healthLabel = { checking: 'Backend…', up: 'Backend', down: 'Backend down' }[health.status]

  const signedIn = account.status === 'signed-in'
  const isOwner = signedIn && account.user.role === 'OWNER'
  const tabs = [
    { id: 'billing', label: 'Billing' },
    { id: 'medicines', label: 'Medicines' },
    { id: 'inventory', label: 'Inventory' },
    ...(isOwner ? [
      { id: 'purchases', label: 'Purchases' },
      { id: 'reports', label: 'Reports' },
      { id: 'data', label: 'Data & backups' },
    ] : []),
  ]
  const currentTab = tabs.some((tab) => tab.id === activeTab) ? activeTab : 'billing'

  return (
      <main className="workspace">
        <header className="topbar">
          <div className="brand-mark" aria-hidden="true">C</div>
          <div>
            <p className="eyebrow">LOCAL WORKSPACE</p>
            <h1>Chemist Shop</h1>
          </div>
          <button
              type="button"
              className={`backend-pill status-${health.status}`}
              onClick={checkBackend}
              disabled={health.status === 'checking'}
              title={healthMessage}
              aria-label={healthMessage}
          >
            <span className="status-dot" aria-hidden="true" />
            {healthLabel}
          </button>
          {signedIn && (
              <button type="button" className="secondary-button mini" onClick={checkOwnerAccess}>
                Check owner access
              </button>
          )}
          <span className="local-badge">Offline-ready setup</span>

          <div className="account-corner">
            {account.status === 'checking' && <span className="corner-text" role="status">Checking sign-in…</span>}
            {account.status === 'signed-out' && (
                <a className="check-button" href="/oauth2/authorization/keycloak">Sign in</a>
            )}
            {signedIn && (
                <>
              <span className="user-chip">
                <span className="avatar" aria-hidden="true">{account.user.username.charAt(0).toUpperCase()}</span>
                <strong>{account.user.username}</strong>
                <span className="role-badge">{account.user.role}</span>
              </span>
                  <button type="button" className="secondary-button" onClick={signOut}>Sign out</button>
                </>
            )}
            {account.status === 'denied' && (
                <>
                  <span className="corner-text error-message" role="alert">Access denied: missing shop role or shop ID</span>
                  <button type="button" className="secondary-button" onClick={signOut}>Sign out</button>
                </>
            )}
          </div>
        </header>

        {account.status === 'unavailable' && (
            <p className="error-message" role="alert">{account.message}</p>
        )}
        {accessMessage && <p className="access-message" role="status">{accessMessage}</p>}

        {!signedIn && (
            <section className="welcome">
              <p className="eyebrow">OWNER AND STAFF ACCESS</p>
              <h2>Sign in to your local shop workspace.</h2>
              <p className="welcome-copy">
                Authentication is handled by the local Keycloak service. The browser
                receives only an application session cookie; tokens stay on the backend.
              </p>
            </section>
        )}

        {signedIn && (
            <>
              <nav className="tabs" aria-label="Shop sections">
                {tabs.map((tab) => (
                    <button
                        key={tab.id}
                        type="button"
                        className="tab"
                        aria-current={tab.id === currentTab ? 'page' : undefined}
                        onClick={() => setActiveTab(tab.id)}
                    >
                      {tab.label}
                    </button>
                ))}
              </nav>

              <div className="tab-panel">
                {currentTab === 'billing' && (
                    <BillingManager
                        csrfToken={csrfToken}
                        role={account.user.role}
                        onStockChanged={() => setBatchRefresh((current) => current + 1)}
                    />
                )}
                {currentTab === 'medicines' && <MedicineCatalog csrfToken={csrfToken} />}
                {currentTab === 'inventory' && <BatchInventory refreshKey={batchRefresh} />}
                {currentTab === 'purchases' && isOwner && (
                    <PurchaseManager
                        csrfToken={csrfToken}
                        onStockChanged={() => setBatchRefresh((current) => current + 1)}
                    />
                )}
                {currentTab === 'reports' && isOwner && <Reports />}
                {currentTab === 'data' && isOwner && (
                    <DataManagement
                        csrfToken={csrfToken}
                        onDataChanged={() => setBatchRefresh((current) => current + 1)}
                    />
                )}
              </div>
            </>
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
