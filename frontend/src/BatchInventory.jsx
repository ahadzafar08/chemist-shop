import { useEffect, useState } from 'react'

function BatchInventory({ refreshKey }) {
  const [batches, setBatches] = useState([])
  const [medicines, setMedicines] = useState([])
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    Promise.all([
      fetch('/api/staff/batches', { credentials: 'same-origin' }),
      fetch('/api/staff/medicines?query=', { credentials: 'same-origin' }),
    ])
      .then(async ([batchResponse, medicineResponse]) => {
        if (!batchResponse.ok) throw new Error(`Batch list returned HTTP ${batchResponse.status}`)
        if (!medicineResponse.ok) throw new Error(`Medicine list returned HTTP ${medicineResponse.status}`)
        return Promise.all([batchResponse.json(), medicineResponse.json()])
      })
      .then(([batchList, medicineList]) => {
        if (active) {
          setBatches(batchList)
          setMedicines(medicineList)
          setError('')
        }
      })
      .catch((requestError) => {
        if (active) setError(requestError instanceof Error ? requestError.message : 'Batch stock could not be loaded.')
      })
    return () => {
      active = false
    }
  }, [refreshKey])

  const medicineById = new Map(medicines.map((medicine) => [medicine.id, medicine]))
  const date = new Date()
  const today = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`

  return (
    <section className="medicine-catalog" aria-labelledby="batch-heading">
      <div className="catalog-heading">
        <div>
          <p className="eyebrow">BATCH STOCK</p>
          <h2 id="batch-heading">Inventory and expiry</h2>
        </div>
        <p className="catalog-note">Batches are listed by earliest expiry. Expired stock remains visible for review.</p>
      </div>
      {error && <p className="error-message" role="alert">{error}</p>}
      {batches.length === 0
        ? <p className="service-description">No stock batches yet. Confirm a supplier purchase to receive stock.</p>
        : <div className="medicine-results">
          {batches.map((batch) => {
            const medicine = medicineById.get(batch.medicineId)
            const expired = batch.expiryDate < today
            return (
              <article className="purchase-row" key={batch.id}>
                <div>
                  <h4>{medicine?.brandName ?? 'Medicine'} · Batch {batch.batchNumber}</h4>
                  <p>{medicine ? `${medicine.strength} · ${medicine.dosageForm}` : batch.medicineId}</p>
                  <p>Expiry {batch.expiryDate}{expired ? ' · EXPIRED' : ''} · {batch.quantityOnHand} unit(s) on hand</p>
                  <p>Purchase price {batch.purchasePricePerUnit} · MRP {batch.mrpPerUnit} per smallest unit</p>
                </div>
              </article>
            )
          })}
        </div>}
    </section>
  )
}

export default BatchInventory
