import { useEffect, useState } from 'react'

function BatchInventory({ refreshKey }) {
  const [batches, setBatches] = useState([])
  const [medicines, setMedicines] = useState([])
  const [alerts, setAlerts] = useState(null)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')
  const [role, setRole] = useState('')
  const [csrfToken, setCsrfToken] = useState('')
  const [reloadCounter, setReloadCounter] = useState(0)
  const [quantityDrafts, setQuantityDrafts] = useState({})
  const [reasonDrafts, setReasonDrafts] = useState({})
  const [minimumDrafts, setMinimumDrafts] = useState({})
  const [historyBatchId, setHistoryBatchId] = useState('')
  const [history, setHistory] = useState([])
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    let active = true
    Promise.all([
      fetch('/api/staff/batches', { credentials: 'same-origin' }),
      fetch('/api/staff/medicines?query=', { credentials: 'same-origin' }),
      fetch('/api/staff/inventory/alerts', { credentials: 'same-origin' }),
      fetch('/api/me', { credentials: 'same-origin' }),
      fetch('/api/csrf', { credentials: 'same-origin' }),
    ])
      .then(async ([batchResponse, medicineResponse, alertResponse, userResponse, csrfResponse]) => {
        if (!batchResponse.ok) throw new Error(`Batch list returned HTTP ${batchResponse.status}`)
        if (!medicineResponse.ok) throw new Error(`Medicine list returned HTTP ${medicineResponse.status}`)
        if (!alertResponse.ok) throw new Error(`Inventory alerts returned HTTP ${alertResponse.status}`)
        if (!userResponse.ok) throw new Error(`Account check returned HTTP ${userResponse.status}`)
        if (!csrfResponse.ok) throw new Error(`CSRF request returned HTTP ${csrfResponse.status}`)
        return Promise.all([
          batchResponse.json(),
          medicineResponse.json(),
          alertResponse.json(),
          userResponse.json(),
          csrfResponse.json(),
        ])
      })
      .then(([batchList, medicineList, alertList, user, csrf]) => {
        if (active) {
          setBatches(batchList)
          setMedicines(medicineList)
          setAlerts(alertList)
          setRole(user.role)
          setCsrfToken(csrf.token)
          setError('')
        }
      })
      .catch((requestError) => {
        if (active) setError(requestError instanceof Error ? requestError.message : 'Inventory could not be loaded.')
      })
    return () => {
      active = false
    }
  }, [refreshKey, reloadCounter])

  const medicineById = new Map(medicines.map((medicine) => [medicine.id, medicine]))
  const isOwner = role === 'OWNER'

  async function adjustStock(event, batch) {
    event.preventDefault()
    setSaving(true)
    setError('')
    setStatus('')
    try {
      const response = await fetch(`/api/owner/batches/${batch.id}/adjustments`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrfToken },
        body: JSON.stringify({
          newQuantity: Number(quantityDrafts[batch.id] ?? batch.quantityOnHand),
          reason: reasonDrafts[batch.id] ?? '',
        }),
      })
      if (!response.ok) throw new Error((await response.text()) || `Stock correction returned HTTP ${response.status}`)
      setStatus(`Stock corrected for batch ${batch.batchNumber}.`)
      setReasonDrafts((current) => ({ ...current, [batch.id]: '' }))
      setReloadCounter((current) => current + 1)
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'Stock could not be corrected.')
    } finally {
      setSaving(false)
    }
  }

  async function saveMinimumStock(event, medicine) {
    event.preventDefault()
    setSaving(true)
    setError('')
    setStatus('')
    try {
      const response = await fetch(`/api/owner/medicines/${medicine.id}/minimum-stock`, {
        method: 'PATCH',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrfToken },
        body: JSON.stringify({
          minimumStockQuantity: Number(minimumDrafts[medicine.id] ?? medicine.minimumStockQuantity),
        }),
      })
      if (!response.ok) throw new Error((await response.text()) || `Minimum stock update returned HTTP ${response.status}`)
      setStatus(`Minimum stock level saved for ${medicine.brandName}.`)
      setReloadCounter((current) => current + 1)
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'Minimum stock level could not be saved.')
    } finally {
      setSaving(false)
    }
  }

  async function toggleHistory(batchId) {
    if (historyBatchId === batchId) {
      setHistoryBatchId('')
      setHistory([])
      return
    }
    setError('')
    try {
      const response = await fetch(`/api/owner/batches/${batchId}/adjustments`, { credentials: 'same-origin' })
      if (!response.ok) throw new Error(`Adjustment history returned HTTP ${response.status}`)
      setHistory(await response.json())
      setHistoryBatchId(batchId)
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'Adjustment history could not be loaded.')
    }
  }

  return (
    <section className="medicine-catalog" aria-labelledby="batch-heading">
      <div className="catalog-heading">
        <div>
          <p className="eyebrow">BATCH STOCK</p>
          <h2 id="batch-heading">Inventory and expiry</h2>
        </div>
        <p className="catalog-note">Expired batches are excluded from available stock and billing.</p>
      </div>
      {error && <p className="error-message" role="alert">{error}</p>}
      {status && <p className="catalog-status" role="status">{status}</p>}

      {alerts && (
        <div className="inventory-alerts" aria-label="Inventory alerts">
          <section className="alert-group">
            <h3>Low stock</h3>
            {alerts.lowStock.length === 0
              ? <p className="service-description">No medicines are below their minimum stock level.</p>
              : alerts.lowStock.map((alert) => (
                <p key={alert.medicineId} role="status">
                  {alert.medicineName}: {alert.availableQuantity} available; minimum {alert.minimumQuantity}.
                </p>
              ))}
          </section>
          <section className="alert-group">
            <h3>Expired stock</h3>
            {alerts.expired.length === 0
              ? <p className="service-description">No expired stock on hand.</p>
              : alerts.expired.map((alert) => (
                <p key={alert.batchId} role="status">
                  {alert.medicineName} · batch {alert.batchNumber}: expired {alert.expiryDate} · {alert.quantityOnHand} unit(s).
                </p>
              ))}
          </section>
          <section className="alert-group">
            <h3>Expiring within {alerts.nearExpiryDays} days</h3>
            {alerts.nearExpiry.length === 0
              ? <p className="service-description">No batches are nearing expiry.</p>
              : alerts.nearExpiry.map((alert) => (
                <p key={alert.batchId} role="status">
                  {alert.medicineName} · batch {alert.batchNumber}: expires {alert.expiryDate} · {alert.quantityOnHand} unit(s).
                </p>
              ))}
          </section>
        </div>
      )}

      <section className="inventory-levels" aria-labelledby="minimum-stock-heading">
        <h3 id="minimum-stock-heading">Minimum stock levels</h3>
        {medicines.length === 0
          ? <p className="service-description">Add a medicine to set its minimum stock level.</p>
          : medicines.map((medicine) => (
            <div className="medicine-row" key={medicine.id}>
              <div>
                <h4>{medicine.brandName}</h4>
                <p>Alert below {medicine.minimumStockQuantity} unit(s)</p>
              </div>
              {isOwner && (
                <form className="inline-form" onSubmit={(event) => saveMinimumStock(event, medicine)}>
                  <label>
                    Minimum units
                    <input
                      type="number"
                      min="0"
                      max="2147483647"
                      step="1"
                      required
                      value={minimumDrafts[medicine.id] ?? medicine.minimumStockQuantity}
                      onChange={(event) => setMinimumDrafts((current) => ({
                        ...current,
                        [medicine.id]: event.target.value,
                      }))}
                    />
                  </label>
                  <button type="submit" className="secondary-button" disabled={saving || !csrfToken}>Save level</button>
                </form>
              )}
            </div>
          ))}
      </section>

      {batches.length === 0
        ? <p className="service-description">No stock batches yet. Confirm a supplier purchase to receive stock.</p>
        : <div className="medicine-results">
          {batches.map((batch) => {
            const medicine = medicineById.get(batch.medicineId)
            return (
              <article className="purchase-row" key={batch.id}>
                <div className="inventory-batch">
                  <h4>{medicine?.brandName ?? 'Medicine'} · Batch {batch.batchNumber}</h4>
                  <p>{medicine ? `${medicine.strength} · ${medicine.dosageForm}` : batch.medicineId}</p>
                  <p>Expiry {batch.expiryDate} · {batch.quantityOnHand} unit(s) on hand</p>
                  <p>Purchase price {batch.purchasePricePerUnit} · MRP {batch.mrpPerUnit} per smallest unit</p>
                  {isOwner && (
                    <>
                      <form className="inline-form" onSubmit={(event) => adjustStock(event, batch)}>
                        <label>
                          Correct quantity
                          <input
                            type="number"
                            min="0"
                            max="2147483647"
                            step="1"
                            required
                            value={quantityDrafts[batch.id] ?? batch.quantityOnHand}
                            onChange={(event) => setQuantityDrafts((current) => ({
                              ...current,
                              [batch.id]: event.target.value,
                            }))}
                          />
                        </label>
                        <label>
                          Reason
                          <input
                            value={reasonDrafts[batch.id] ?? ''}
                            maxLength="500"
                            required
                            onChange={(event) => setReasonDrafts((current) => ({
                              ...current,
                              [batch.id]: event.target.value,
                            }))}
                          />
                        </label>
                        <button type="submit" className="secondary-button" disabled={saving || !csrfToken}>
                          Save correction
                        </button>
                      </form>
                      <button
                        type="button"
                        className="secondary-button"
                        onClick={() => toggleHistory(batch.id)}
                      >
                        {historyBatchId === batch.id ? 'Hide adjustment history' : 'Adjustment history'}
                      </button>
                      {historyBatchId === batch.id && (
                        <div className="adjustment-history" aria-live="polite">
                          {history.length === 0
                            ? <p>No stock corrections recorded for this batch.</p>
                            : history.map((entry) => (
                              <p key={entry.id}>
                                {entry.adjustedAt}: {entry.previousQuantity} to {entry.newQuantity} units
                                {' · '}{entry.adjustedBy} · {entry.reason}
                              </p>
                            ))}
                        </div>
                      )}
                    </>
                  )}
                </div>
              </article>
            )
          })}
        </div>}
    </section>
  )
}

export default BatchInventory
