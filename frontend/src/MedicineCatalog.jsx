import { useCallback, useEffect, useState } from 'react'

const emptyMedicine = {
  brandName: '',
  composition: '',
  strength: '',
  dosageForm: '',
  allowLooseSale: false,
}

function MedicineCatalog({ csrfToken }) {
  const [query, setQuery] = useState('')
  const [medicines, setMedicines] = useState([])
  const [medicine, setMedicine] = useState(emptyMedicine)
  const [editingId, setEditingId] = useState(null)
  const [status, setStatus] = useState('')
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    let active = true
    fetch('/api/staff/medicines?query=')
      .then((response) => {
        if (!response.ok) throw new Error(`Medicine search returned HTTP ${response.status}`)
        return response.json()
      })
      .then((values) => {
        if (active) setMedicines(values)
      })
      .catch((requestError) => {
        if (active) {
          setError(requestError instanceof Error ? requestError.message : 'Medicine search failed.')
        }
      })
    return () => {
      active = false
    }
  }, [])

  const search = useCallback(async (searchQuery) => {
    setError('')
    try {
      const response = await fetch(`/api/staff/medicines?query=${encodeURIComponent(searchQuery)}`)
      if (!response.ok) throw new Error(`Medicine search returned HTTP ${response.status}`)
      setMedicines(await response.json())
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'Medicine search failed.')
    }
  }, [])

  function updateField(event) {
    const { name, value } = event.target
    setMedicine((current) => ({ ...current, [name]: value }))
  }

  function startEdit(item) {
    setEditingId(item.id)
    setMedicine({
      brandName: item.brandName,
      composition: item.composition,
      strength: item.strength,
      dosageForm: item.dosageForm,
      allowLooseSale: item.allowLooseSale,
    })
    setStatus('')
    setError('')
  }

  function cancelEdit() {
    setEditingId(null)
    setMedicine(emptyMedicine)
    setStatus('')
  }

  async function saveMedicine(event) {
    event.preventDefault()
    setSaving(true)
    setStatus('')
    setError('')

    try {
      const response = await fetch(
        editingId ? `/api/staff/medicines/${editingId}` : '/api/staff/medicines',
        {
          method: editingId ? 'PUT' : 'POST',
          credentials: 'same-origin',
          headers: {
            'Content-Type': 'application/json',
            'X-CSRF-TOKEN': csrfToken,
          },
          body: JSON.stringify(medicine),
        },
      )
      if (!response.ok) {
        const detail = await response.text()
        throw new Error(detail || `Saving medicine returned HTTP ${response.status}`)
      }

      setMedicine(emptyMedicine)
      setEditingId(null)
      setStatus(editingId ? 'Medicine updated.' : 'Medicine added.')
      await search('')
      setQuery('')
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'Medicine could not be saved.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <section className="medicine-catalog" aria-labelledby="medicine-heading">
      <div className="catalog-heading">
        <div>
          <p className="eyebrow">MEDICINE CATALOG</p>
          <h2 id="medicine-heading">Medicines</h2>
        </div>
        <p className="catalog-note">Batch quantities, expiry and pricing are shown in inventory.</p>
      </div>

      <form className="medicine-search" onSubmit={(event) => {
        event.preventDefault()
        search(query)
      }}>
        <label htmlFor="medicine-query">Search brand or composition</label>
        <div className="search-row">
          <input
            id="medicine-query"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            maxLength={255}
          />
          <button type="submit" className="secondary-button">Search</button>
        </div>
      </form>

      <form className="medicine-form" onSubmit={saveMedicine}>
        <h3>{editingId ? 'Edit medicine' : 'Add medicine'}</h3>
        <div className="medicine-fields">
          <label>
            Brand name
            <input name="brandName" value={medicine.brandName} onChange={updateField} maxLength={255} required />
          </label>
          <label>
            Composition
            <input name="composition" value={medicine.composition} onChange={updateField} maxLength={500} required />
          </label>
          <label>
            Strength
            <input name="strength" value={medicine.strength} onChange={updateField} maxLength={120} required />
          </label>
          <label>
            Dosage form
            <input name="dosageForm" value={medicine.dosageForm} onChange={updateField} maxLength={120} required />
          </label>
          <label className="checkbox-field">
            <input
              name="allowLooseSale"
              type="checkbox"
              checked={medicine.allowLooseSale}
              onChange={(event) => setMedicine((current) => ({ ...current, allowLooseSale: event.target.checked }))}
            />
            Allow sale in loose smallest units
          </label>
        </div>
        <div className="account-actions">
          <button type="submit" className="check-button" disabled={saving || !csrfToken}>
            {saving ? 'Saving…' : editingId ? 'Save changes' : 'Add medicine'}
          </button>
          {editingId && <button type="button" className="secondary-button" onClick={cancelEdit}>Cancel</button>}
        </div>
      </form>

      {status && <p className="catalog-status" role="status">{status}</p>}
      {error && <p className="error-message" role="alert">{error}</p>}

      <div className="medicine-results" aria-live="polite">
        {medicines.length === 0
          ? <p className="service-description">No matching medicines.</p>
          : medicines.map((item) => (
            <article className="medicine-row" key={item.id}>
              <div>
                <h3>{item.brandName}</h3>
                <p>{item.composition} · {item.strength} · {item.dosageForm}</p>
              </div>
              <button type="button" className="secondary-button" onClick={() => startEdit(item)}>Edit</button>
            </article>
          ))}
      </div>
    </section>
  )
}

export default MedicineCatalog
