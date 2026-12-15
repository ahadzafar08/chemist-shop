import { useCallback, useEffect, useMemo, useState } from 'react'
import PrintableBill from './PrintableBill'
import { apiError } from './apiError'

const emptyLine = { medicineId: '', stockBatchId: '', packQuantity: '0', looseQuantity: '0' }

function localDate() {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function amountInCents(amount) {
  const [whole, fraction = ''] = String(amount).split('.')
  return Number(whole) * 100 + Number(`${fraction}00`.slice(0, 2))
}

function formatCents(cents) {
  return `${Math.trunc(cents / 100)}.${String(cents % 100).padStart(2, '0')}`
}

function returnedPackCount(returns, billLineId) {
  return returns.reduce((count, billReturn) => count + billReturn.items
    .filter((item) => item.billLineId === billLineId)
    .reduce((sum, item) => sum + item.packQuantity, 0), 0)
}

function BillingManager({ csrfToken, role, onStockChanged }) {
  const [medicines, setMedicines] = useState([])
  const [batches, setBatches] = useState([])
  const [bills, setBills] = useState([])
  const [items, setItems] = useState([emptyLine])
  const [paymentMethods, setPaymentMethods] = useState({})
  const [printBill, setPrintBill] = useState(null)
  const [returnForm, setReturnForm] = useState(null)
  const [cancelBillId, setCancelBillId] = useState('')
  const [cancelReason, setCancelReason] = useState('')
  const [status, setStatus] = useState('')
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)
  const [savingReturn, setSavingReturn] = useState(false)
  const [savingCancellation, setSavingCancellation] = useState(false)
  const [returnError, setReturnError] = useState('')

  const medicineById = useMemo(
    () => new Map(medicines.map((medicine) => [medicine.id, medicine])),
    [medicines],
  )
  const batchById = useMemo(
    () => new Map(batches.map((batch) => [batch.id, batch])),
    [batches],
  )

  const refreshBills = useCallback(async () => {
    const response = await fetch('/api/staff/bills', { credentials: 'same-origin' })
    if (!response.ok) throw await apiError(response, 'Bill list could not be loaded.')
    setBills(await response.json())
  }, [])

  const refreshStockAndMedicines = useCallback(async () => {
    const [batchResponse, medicineResponse] = await Promise.all([
      fetch('/api/staff/batches', { credentials: 'same-origin' }),
      fetch('/api/staff/medicines?query=', { credentials: 'same-origin' }),
    ])
    if (!batchResponse.ok) throw await apiError(batchResponse, 'Batch list could not be loaded.')
    if (!medicineResponse.ok) throw await apiError(medicineResponse, 'Medicine list could not be loaded.')
    const [batchList, medicineList] = await Promise.all([batchResponse.json(), medicineResponse.json()])
    setBatches(batchList)
    setMedicines(medicineList)
  }, [])

  useEffect(() => {
    let active = true
    Promise.all([
      fetch('/api/staff/batches', { credentials: 'same-origin' }),
      fetch('/api/staff/medicines?query=', { credentials: 'same-origin' }),
      fetch('/api/staff/bills', { credentials: 'same-origin' }),
    ])
      .then(async ([batchResponse, medicineResponse, billResponse]) => {
        if (!batchResponse.ok) throw await apiError(batchResponse, 'Batch list could not be loaded.')
        if (!medicineResponse.ok) throw await apiError(medicineResponse, 'Medicine list could not be loaded.')
        if (!billResponse.ok) throw await apiError(billResponse, 'Bill list could not be loaded.')
        return Promise.all([
          batchResponse.json(),
          medicineResponse.json(),
          billResponse.json(),
        ])
      })
      .then(([batchList, medicineList, billList]) => {
        if (active) {
          setBatches(batchList)
          setMedicines(medicineList)
          setBills(billList)
          setError('')
        }
      })
      .catch((requestError) => {
        if (active) {
          setError(requestError instanceof Error ? requestError.message : 'Billing data could not be loaded.')
        }
      })
    return () => {
      active = false
    }
  }, [])

  function availableBatches(medicineId) {
    const today = localDate()
    return batches
      .filter((batch) => batch.medicineId === medicineId
        && batch.expiryDate >= today
        && batch.quantityOnHand > 0)
      .sort((left, right) => left.expiryDate.localeCompare(right.expiryDate))
  }

  function updateMedicine(index, medicineId) {
    const selectedBatch = availableBatches(medicineId)[0]
    const medicine = medicineById.get(medicineId)
    setItems((current) => current.map((item, itemIndex) => (
      itemIndex === index
        ? {
          medicineId,
          stockBatchId: selectedBatch?.id ?? '',
          packQuantity: selectedBatch && !medicine?.allowLooseSale ? '1' : '0',
          looseQuantity: selectedBatch && medicine?.allowLooseSale ? '1' : '0',
        }
        : item
    )))
  }

  function updateBatch(index, stockBatchId) {
    const batch = batchById.get(stockBatchId)
    const medicine = batch ? medicineById.get(batch.medicineId) : null
    setItems((current) => current.map((item, itemIndex) => (
      itemIndex === index
        ? {
          ...item,
          stockBatchId,
          packQuantity: batch && !medicine?.allowLooseSale ? '1' : '0',
          looseQuantity: batch && medicine?.allowLooseSale ? '1' : '0',
        }
        : item
    )))
  }

  function updateSaleQuantity(index, field, quantity) {
    setItems((current) => current.map((item, itemIndex) => (
      itemIndex === index ? { ...item, [field]: quantity } : item
    )))
  }

  const totalCents = items.reduce((sum, item) => {
    const batch = batchById.get(item.stockBatchId)
    const quantity = batch
      ? Number(item.packQuantity) * batch.packSize + Number(item.looseQuantity)
      : 0
    return sum + (batch && Number.isSafeInteger(quantity) && quantity > 0
      ? amountInCents(batch.mrpPerUnit) * quantity
      : 0)
  }, 0)

  const closePrintBill = useCallback(() => setPrintBill(null), [])

  async function saveDraft(event) {
    event.preventDefault()
    setSaving(true)
    setError('')
    setStatus('')
    try {
      const response = await fetch('/api/staff/bills', {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrfToken },
        body: JSON.stringify({
          items: items.map((item) => ({
            stockBatchId: item.stockBatchId,
            packQuantity: Number(item.packQuantity),
            looseQuantity: Number(item.looseQuantity),
          })),
        }),
      })
      if (!response.ok) {
        throw await apiError(response, 'Bill draft could not be saved.')
      }
      const result = await response.json()
      setItems([emptyLine])
      setStatus(`Draft saved for ${result.bill.total}. Stock is unchanged until confirmation.`)
      try {
        await refreshBills()
      } catch (requestError) {
        setError(`Draft was saved, but bills could not be refreshed: ${requestError.message}`)
      }
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'Bill draft could not be saved.')
    } finally {
      setSaving(false)
    }
  }

  async function confirmBill(id) {
    setError('')
    setStatus('')
    try {
      const response = await fetch(`/api/staff/bills/${id}/confirm`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrfToken },
        body: JSON.stringify({ paymentMethod: paymentMethods[id] ?? 'CASH' }),
      })
      if (!response.ok) {
        throw await apiError(response, 'Bill confirmation failed.')
      }
      const result = await response.json()
      setStatus(`${result.bill.billNumber} confirmed and paid by ${result.payment.paymentMethod}.`)
      onStockChanged()
      try {
        await Promise.all([refreshBills(), refreshStockAndMedicines()])
      } catch (requestError) {
        setError(`Bill is confirmed, but inventory or bills could not be refreshed: ${requestError.message}`)
      }
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'Bill could not be confirmed.')
    }
  }

  async function submitReturn(event, billView) {
    setReturnError('')
    event.preventDefault()
    if (!returnForm || returnForm.billId !== billView.bill.id) return
    setSavingReturn(true)
    setError('')
    setStatus('')
    try {
      const returnItems = returnForm.items
        .filter((item) => Number(item.packQuantity) > 0)
        .map((item) => ({ billLineId: item.billLineId, packQuantity: Number(item.packQuantity) }))
      const response = await fetch(`/api/staff/bills/${billView.bill.id}/returns`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrfToken },
        body: JSON.stringify({
          idempotencyKey: returnForm.idempotencyKey,
          reason: returnForm.reason,
          items: returnItems,
        }),
      })
      if (!response.ok) {
        throw await apiError(response, 'Return could not be recorded.')
      }
      const result = await response.json()
      setReturnForm(null)
      setStatus(`Return recorded. Cash refund: ${formatCents(amountInCents(result.refund.amount))}.`)
      onStockChanged()
      try {
        await Promise.all([refreshBills(), refreshStockAndMedicines()])
      } catch (requestError) {
        setError(`Return was recorded, but bills or stock could not be refreshed: ${requestError.message}`)
      }
    } catch (requestError) {
      setReturnError(
          requestError instanceof Error
              ? requestError.message
              : 'Return could not be recorded.'
      )
    } finally {
      setSavingReturn(false)
    }
  }

  async function cancelBill(event, billId) {
    event.preventDefault()
    setSavingCancellation(true)
    setError('')
    setStatus('')
    try {
      const response = await fetch(`/api/owner/bills/${billId}/cancel`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrfToken },
        body: JSON.stringify({ reason: cancelReason }),
      })
      if (!response.ok) {
        throw await apiError(response, 'Bill cancellation failed.')
      }
      const result = await response.json()
      setCancelBillId('')
      setCancelReason('')
      setStatus(`${result.bill.billNumber} cancelled. Cash refund: ${formatCents(amountInCents(result.cancellationRefund.amount))}.`)
      onStockChanged()
      try {
        await Promise.all([refreshBills(), refreshStockAndMedicines()])
      } catch (requestError) {
        setError(`Bill was cancelled, but bills or stock could not be refreshed: ${requestError.message}`)
      }
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'Bill cancellation failed.')
    } finally {
      setSavingCancellation(false)
    }
  }

  return (
    <section className="medicine-catalog" aria-labelledby="billing-heading">
      <div className="catalog-heading">
        <div>
          <p className="eyebrow">OWNER AND STAFF · SALES</p>
          <h2 id="billing-heading">Billing</h2>
        </div>
        <p className="catalog-note">Prices use each batch’s MRP. Totals are exact; GST, discounts and rounding are deferred.</p>
      </div>

      <form className="medicine-form" onSubmit={saveDraft}>
        <h3>Prepare a bill</h3>
        {items.map((item, index) => {
          const candidates = availableBatches(item.medicineId)
          const selectedBatch = batchById.get(item.stockBatchId)
          const medicine = medicineById.get(item.medicineId)
          const packQuantity = Number(item.packQuantity)
          const looseQuantity = Number(item.looseQuantity)
          const quantity = selectedBatch
            ? packQuantity * selectedBatch.packSize + looseQuantity
            : 0
          const quantityValid = selectedBatch
            && Number.isSafeInteger(quantity)
            && quantity > 0
            && quantity <= selectedBatch.quantityOnHand
            && Number.isSafeInteger(packQuantity)
            && Number.isSafeInteger(looseQuantity)
            && packQuantity >= 0
            && looseQuantity >= 0
            && (medicine?.allowLooseSale || looseQuantity === 0)
          return (
            <fieldset className="purchase-line" key={index}>
              <legend>Item {index + 1}</legend>
              <div className="medicine-fields">
                <label>
                  Medicine
                  <select value={item.medicineId} onChange={(event) => updateMedicine(index, event.target.value)} required>
                    <option value="">Select a medicine</option>
                    {medicines.map((entry) => (
                      <option value={entry.id} key={entry.id}>{entry.brandName} · {entry.strength}</option>
                    ))}
                  </select>
                </label>
                <label>
                  Batch · earliest unexpired batch selected first
                  <select
                    value={item.stockBatchId}
                    onChange={(event) => updateBatch(index, event.target.value)}
                    required
                    disabled={!item.medicineId}
                  >
                    <option value="">Select an in-stock unexpired batch</option>
                    {candidates.map((batch) => (
                      <option value={batch.id} key={batch.id}>
                        {batch.batchNumber} · expires {batch.expiryDate} · {batch.quantityOnHand} units · MRP {batch.mrpPerUnit}/unit
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Complete packs ({selectedBatch?.packSize ?? '—'} units per pack)
                  <input
                    type="number"
                    min="0"
                    step="1"
                    max={selectedBatch ? Math.floor(selectedBatch.quantityOnHand / selectedBatch.packSize) : undefined}
                    value={item.packQuantity}
                    onChange={(event) => updateSaleQuantity(index, 'packQuantity', event.target.value)}
                    required
                    disabled={!selectedBatch}
                  />
                </label>
                <label>
                  Loose units
                  <input
                    type="number"
                    min="0"
                    step="1"
                    max={selectedBatch?.quantityOnHand}
                    value={item.looseQuantity}
                    onChange={(event) => updateSaleQuantity(index, 'looseQuantity', event.target.value)}
                    required
                    disabled={!selectedBatch || !medicine?.allowLooseSale}
                  />
                </label>
              </div>
              {selectedBatch && (
                <p className="service-description">
                  {medicine?.allowLooseSale
                    ? 'Record complete packs and loose units separately.'
                    : `Complete packs only (${selectedBatch.packSize} units per pack).`}
                  {' '}Line amount: {quantityValid
                    ? formatCents(amountInCents(selectedBatch.mrpPerUnit) * quantity)
                    : 'Enter a valid available quantity.'}
                </p>
              )}
              {items.length > 1 && (
                <button type="button" className="secondary-button" onClick={() => setItems((current) => current.filter((_, itemIndex) => itemIndex !== index))}>
                  Remove item
                </button>
              )}
            </fieldset>
          )
        })}
        <p className="bill-total">Bill total: {formatCents(totalCents)}</p>
        <div className="account-actions">
          <button type="button" className="secondary-button" onClick={() => setItems((current) => [...current, emptyLine])}>
            Add another item
          </button>
          <button
            type="submit"
            className="check-button"
            disabled={saving || !csrfToken || items.some((item) => {
              const batch = batchById.get(item.stockBatchId)
              const medicine = medicineById.get(item.medicineId)
              const packQuantity = Number(item.packQuantity)
              const looseQuantity = Number(item.looseQuantity)
              const quantity = batch ? packQuantity * batch.packSize + looseQuantity : 0
              return !batch || !Number.isSafeInteger(packQuantity) || packQuantity < 0
                || !Number.isSafeInteger(looseQuantity) || looseQuantity < 0
                || quantity <= 0
                || quantity > batch.quantityOnHand
                || (!medicine?.allowLooseSale && looseQuantity !== 0)
            })}
          >
            {saving ? 'Saving…' : 'Save bill draft'}
          </button>
        </div>
      </form>

      {status && <p className="catalog-status" role="status">{status}</p>}
      {error && <p className="error-message" role="alert">{error}</p>}

      {printBill && <PrintableBill billView={printBill} onClose={closePrintBill} />}

      <div className="medicine-results">
        <h3>Saved bills</h3>
        {bills.length === 0
          ? <p className="service-description">No bills recorded.</p>
          : bills.map(({ bill, items: billItems, payment, returns = [], cancellationRefund }) => (
            <article className="purchase-row" key={bill.id}>
              <div>
                <h4>{bill.billNumber ?? 'Draft'} · {bill.status} · {formatCents(amountInCents(bill.total))}</h4>
                {billItems.map((item) => (
                  <p key={item.id}>
                    {item.medicineName} · Batch {item.batchNumber} · {item.saleUnitsRecorded
                      ? `${item.packQuantity} pack(s) + ${item.looseQuantity} loose unit(s)`
                      : `${item.quantity} unit(s), pack/loose type not recorded`}
                    {' '}× {formatCents(amountInCents(item.unitPrice))} = {formatCents(amountInCents(item.lineTotal))}
                  </p>
                ))}
                {payment && <p>Paid {formatCents(amountInCents(payment.amount))} by {payment.paymentMethod} at {payment.paidAt}</p>}
                  {bill.cancellationReason && (
                    <p>Cancellation: {bill.cancellationReason} · {bill.cancelledBy} at {bill.cancelledAt}
                      {cancellationRefund && ` · Cash refunded ${formatCents(amountInCents(cancellationRefund.amount))}`}
                    </p>
                  )}
                  {returns.map(({ billReturn, items: returnedItems, refund }) => (
                    <p key={billReturn.id}>
                      Return · {billReturn.reason} · {billReturn.returnedBy} at {billReturn.returnedAt}
                      {' '}· Cash refunded {formatCents(amountInCents(refund.amount))}
                      {returnedItems.map((returned) => {
                        const soldItem = billItems.find((item) => item.id === returned.billLineId)
                        return ` · ${soldItem?.medicineName ?? 'Item'}: ${returned.packQuantity} pack(s)`
                      })}
                    </p>
                  ))}
                </div>
              {bill.status === 'DRAFT' && (
                <div className="bill-confirm">
                  <label>
                    Payment
                    <select
                      value={paymentMethods[bill.id] ?? 'CASH'}
                      onChange={(event) => setPaymentMethods((current) => ({ ...current, [bill.id]: event.target.value }))}
                    >
                      <option value="CASH">Cash</option>
                      <option value="UPI">UPI</option>
                      <option value="CARD">Card</option>
                    </select>
                  </label>
                  <button type="button" className="check-button" onClick={() => confirmBill(bill.id)} disabled={!csrfToken}>
                    Confirm and pay
                  </button>
                </div>
              )}
              {bill.status === 'CONFIRMED' && (
                <div className="account-actions">
                  <button type="button" className="secondary-button" onClick={() => setPrintBill({ bill, items: billItems, payment })}>
                    Print / Save PDF
                  </button>
                  {billItems.some((item) => item.packQuantity > returnedPackCount(returns, item.id)) && (
                    <button
                      type="button"
                      className="secondary-button"
                      onClick={() => setReturnForm({
                        billId: bill.id,
                        idempotencyKey: globalThis.crypto.randomUUID(),
                        reason: '',
                        items: billItems.map((item) => ({ billLineId: item.id, packQuantity: '0' })),
                      })}
                    >
                      Record return
                    </button>
                  )}
                  {role === 'OWNER' && (
                    <button type="button" className="secondary-button" onClick={() => setCancelBillId(bill.id)}>
                      Cancel bill
                    </button>
                  )}
                </div>
              )}
              {returnForm?.billId === bill.id && (
                <form className="medicine-form" onSubmit={(event) => submitReturn(event, { bill, items: billItems })}>
                  <h4>Return complete packs</h4>

                  {returnError && (
                      <div className="return-error" role="alert">
                        ⚠ {returnError}
                      </div>
                  )}

                  <label>
                    Reason
                    <input
                        value={returnForm.reason}
                        onChange={(event) =>
                            setReturnForm((current) => ({
                              ...current,
                              reason: event.target.value,
                            }))
                        }
                        maxLength="500"
                        required
                    />
                  </label>
                  {billItems.map((item) => {
                    const alreadyReturned = returnedPackCount(returns, item.id)
                    const remainingPacks = item.packQuantity - alreadyReturned
                    return (
                      <label key={item.id}>
                        {item.medicineName} · Batch {item.batchNumber} · {remainingPacks} pack(s) returnable
                        <input
                          type="number"
                          min="0"
                          max={remainingPacks}
                          step="1"
                          value={returnForm.items.find((entry) => entry.billLineId === item.id)?.packQuantity ?? '0'}
                          onChange={(event) => setReturnForm((current) => ({
                            ...current,
                            items: current.items.map((entry) => entry.billLineId === item.id
                              ? { ...entry, packQuantity: event.target.value }
                              : entry),
                          }))}
                          disabled={remainingPacks === 0}
                        />
                      </label>
                    )
                  })}
                  <div className="account-actions">
                    <button
                      type="submit"
                      className="check-button"
                      disabled={savingReturn || !csrfToken
                        || !returnForm.reason.trim()
                        || !returnForm.items.some((item) => Number(item.packQuantity) > 0)}
                    >
                      {savingReturn ? 'Recording…' : 'Record cash refund'}
                    </button>
                    <button type="button" className="secondary-button" onClick={() => setReturnForm(null)}>
                      Close
                    </button>
                  </div>
                </form>
              )}
              {role === 'OWNER' && cancelBillId === bill.id && (
                <form className="medicine-form" onSubmit={(event) => cancelBill(event, bill.id)}>
                  <h4>Cancel bill</h4>
                  <label>
                    Reason
                    <input
                      value={cancelReason}
                      onChange={(event) => setCancelReason(event.target.value)}
                      maxLength="500"
                      required
                    />
                  </label>
                  <div className="account-actions">
                    <button type="submit" className="check-button" disabled={savingCancellation || !csrfToken}>
                      {savingCancellation ? 'Cancelling…' : 'Confirm cancellation and cash refund'}
                    </button>
                    <button type="button" className="secondary-button" onClick={() => setCancelBillId('')}>
                      Close
                    </button>
                  </div>
                </form>
              )}
            </article>
          ))}
      </div>
    </section>
  )
}

export default BillingManager
