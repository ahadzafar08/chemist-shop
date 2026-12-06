import { useCallback, useEffect, useState } from 'react'
import DataManagement from './DataManagement'

const blankItem = () => ({
  medicineId: '',
  batchNumber: '',
  expiryDate: '',
  packSize: '1',
  packs: '1',
  purchasePricePerUnit: '',
  mrpPerUnit: '',
})

function PurchaseManager({ csrfToken, onStockChanged }) {
  const [medicines, setMedicines] = useState([])
  const [purchases, setPurchases] = useState([])
  const [supplierName, setSupplierName] = useState('')
  const [supplierBillNumber, setSupplierBillNumber] = useState('')
  const [supplierBillDate, setSupplierBillDate] = useState('')
  const [items, setItems] = useState([blankItem()])
  const [status, setStatus] = useState('')
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)

  const refreshPurchases = useCallback(async () => {
    const response = await fetch('/api/owner/purchases', { credentials: 'same-origin' })
    if (!response.ok) throw new Error(`Purchase list returned HTTP ${response.status}`)
    setPurchases(await response.json())
  }, [])

  useEffect(() => {
    let active = true
    Promise.all([
      fetch('/api/staff/medicines?query=', { credentials: 'same-origin' }),
      fetch('/api/owner/purchases', { credentials: 'same-origin' }),
    ])
      .then(async ([medicineResponse, purchaseResponse]) => {
        if (!medicineResponse.ok) throw new Error(`Medicine list returned HTTP ${medicineResponse.status}`)
        if (!purchaseResponse.ok) throw new Error(`Purchase list returned HTTP ${purchaseResponse.status}`)
        return Promise.all([medicineResponse.json(), purchaseResponse.json()])
      })
      .then(([medicineList, purchaseList]) => {
        if (active) {
          setMedicines(medicineList)
          setPurchases(purchaseList)
        }
      })
      .catch((requestError) => {
        if (active) setError(requestError instanceof Error ? requestError.message : 'Purchase data could not be loaded.')
      })
    return () => {
      active = false
    }
  }, [])

  function updateItem(index, field, value) {
    setItems((current) => current.map((item, itemIndex) => (
      itemIndex === index ? { ...item, [field]: value } : item
    )))
  }

  async function saveDraft(event) {
    event.preventDefault()
    setSaving(true)
    setError('')
    setStatus('')
    try {
      const response = await fetch('/api/owner/purchases', {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrfToken },
        body: JSON.stringify({
          supplierName,
          supplierBillNumber,
          supplierBillDate,
          items: items.map((item) => ({
            ...item,
            packSize: Number(item.packSize),
            packs: Number(item.packs),
          })),
        }),
      })
      if (!response.ok) {
        const detail = await response.text()
        throw new Error(detail || `Purchase could not be saved (HTTP ${response.status})`)
      }

      setSupplierName('')
      setSupplierBillNumber('')
      setSupplierBillDate('')
      setItems([blankItem()])
      setStatus('Purchase saved as a draft. Stock has not changed.')
      try {
        await refreshPurchases()
      } catch (requestError) {
        setError(`Draft was saved, but the purchase list could not be refreshed: ${requestError.message}`)
      }
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'Purchase could not be saved.')
    } finally {
      setSaving(false)
    }
  }

  async function confirmPurchase(id) {
    setError('')
    setStatus('')
    try {
      const response = await fetch(`/api/owner/purchases/${id}/confirm`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'X-CSRF-TOKEN': csrfToken },
      })
      if (!response.ok) {
        const detail = await response.text()
        throw new Error(detail || `Purchase confirmation failed (HTTP ${response.status})`)
      }
      setStatus('Purchase confirmed. Its units are now included in stock.')
      onStockChanged()
      try {
        await refreshPurchases()
      } catch (requestError) {
        setError(`Purchase was confirmed, but the purchase list could not be refreshed: ${requestError.message}`)
      }
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'Purchase could not be confirmed.')
    }
  }

  return (
    <section className="medicine-catalog purchase-manager" aria-labelledby="purchase-heading">
      <div className="catalog-heading">
        <div>
          <p className="eyebrow">OWNER · STOCK IN</p>
          <h2 id="purchase-heading">Supplier purchases</h2>
        </div>
        <p className="catalog-note">Drafts do not change stock. Confirm only after checking the supplier bill.</p>
      </div>

      <form className="medicine-form" onSubmit={saveDraft}>
        <h3>Record a purchase draft</h3>
        <div className="medicine-fields">
          <label>
            Supplier
            <input value={supplierName} onChange={(event) => setSupplierName(event.target.value)} maxLength={255} required />
          </label>
          <label>
            Supplier bill number
            <input value={supplierBillNumber} onChange={(event) => setSupplierBillNumber(event.target.value)} maxLength={120} required />
          </label>
          <label>
            Supplier bill date
            <input type="date" value={supplierBillDate} onChange={(event) => setSupplierBillDate(event.target.value)} required />
          </label>
        </div>

        {items.map((item, index) => (
          <fieldset className="purchase-line" key={index}>
            <legend>Item {index + 1}</legend>
            <div className="medicine-fields">
              <label>
                Medicine
                <select value={item.medicineId} onChange={(event) => updateItem(index, 'medicineId', event.target.value)} required>
                  <option value="">Select a medicine</option>
                  {medicines.map((medicine) => (
                    <option value={medicine.id} key={medicine.id}>
                      {medicine.brandName} · {medicine.strength} · {medicine.dosageForm}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Batch number
                <input value={item.batchNumber} onChange={(event) => updateItem(index, 'batchNumber', event.target.value)} maxLength={100} required />
              </label>
              <label>
                Expiry date
                <input type="date" value={item.expiryDate} onChange={(event) => updateItem(index, 'expiryDate', event.target.value)} required />
              </label>
              <label>
                Smallest units per pack
                <input type="number" min="1" step="1" value={item.packSize} onChange={(event) => updateItem(index, 'packSize', event.target.value)} required />
              </label>
              <label>
                Packs
                <input type="number" min="1" step="1" value={item.packs} onChange={(event) => updateItem(index, 'packs', event.target.value)} required />
              </label>
              <label>
                Purchase price per smallest unit
                <input type="number" min="0.01" step="0.01" value={item.purchasePricePerUnit} onChange={(event) => updateItem(index, 'purchasePricePerUnit', event.target.value)} required />
              </label>
              <label>
                MRP per smallest unit
                <input type="number" min="0.01" step="0.01" value={item.mrpPerUnit} onChange={(event) => updateItem(index, 'mrpPerUnit', event.target.value)} required />
              </label>
            </div>
            {items.length > 1 && (
              <button type="button" className="secondary-button" onClick={() => setItems((current) => current.filter((_, itemIndex) => itemIndex !== index))}>
                Remove item
              </button>
            )}
          </fieldset>
        ))}

        <div className="account-actions">
          <button type="button" className="secondary-button" onClick={() => setItems((current) => [...current, blankItem()])}>
            Add another item
          </button>
          <button type="submit" className="check-button" disabled={saving || !csrfToken || medicines.length === 0}>
            {saving ? 'Saving…' : 'Save draft'}
          </button>
        </div>
      </form>

      {status && <p className="catalog-status" role="status">{status}</p>}
      {error && <p className="error-message" role="alert">{error}</p>}

      <div className="medicine-results">
        <h3>Recorded supplier bills</h3>
        {purchases.length === 0
          ? <p className="service-description">No purchases recorded.</p>
          : purchases.map(({ purchase, items: purchaseItems }) => (
            <article className="purchase-row" key={purchase.id}>
              <div>
                <h4>{purchase.supplierName} · Bill {purchase.supplierBillNumber}</h4>
                <p>{purchase.supplierBillDate} · {purchaseItems.length} item(s) · {purchase.status}</p>
                {purchaseItems.map((item) => (
                  <p key={item.id}>
                    Batch {item.batchNumber}: {item.packs} × {item.packSize} = {item.unitsReceived} units; expires {item.expiryDate}
                  </p>
                ))}
              </div>
              {purchase.status === 'DRAFT' && (
                <button type="button" className="check-button" onClick={() => confirmPurchase(purchase.id)} disabled={!csrfToken}>
                  Confirm purchase
                </button>
              )}
            </article>
          ))}
      </div>
      <DataManagement csrfToken={csrfToken} onDataChanged={onStockChanged} />
    </section>
  )
}

export default PurchaseManager
