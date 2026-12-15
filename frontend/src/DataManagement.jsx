import { useEffect, useRef, useState } from 'react'
import './DataManagement.css'
import { apiError } from './apiError'

const MAX_FILE_BYTES = 20 * 1024 * 1024

function DataManagement({ csrfToken, onDataChanged }) {
  const backupInput = useRef(null)
  const csvInput = useRef(null)
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [backupStatus, setBackupStatus] = useState('Checking scheduled backup status…')

  useEffect(() => {
    let active = true
    fetch('/api/owner/data/backups/status', { credentials: 'same-origin' })
      .then(async (response) => {
        if (!response.ok) throw await apiError(response, 'Backup status could not be loaded.')
        return response.json()
      })
      .then((result) => {
        if (!active) return
        setBackupStatus(result.successful
          ? `Last ${result.type.toLowerCase()} backup completed at ${result.completedAt}.`
          : result.type === 'NOT_RUN'
            ? result.message
            : `${result.message} Check the external drive and application logs.`)
      })
      .catch((requestError) => {
        if (active) {
          setBackupStatus(requestError instanceof Error
            ? requestError.message
            : 'Scheduled backup status could not be loaded.')
        }
      })
    return () => {
      active = false
    }
  }, [])

  async function downloadFile(url, fallbackName) {
    setBusy(true)
    setError('')
    setMessage('')
    try {
      const response = await fetch(url, { credentials: 'same-origin' })
      if (!response.ok) throw await apiError(response, 'Download failed.')
      const blob = await response.blob()
      const contentDisposition = response.headers.get('Content-Disposition') || ''
      const filename = contentDisposition.match(/filename="?([^";]+)"?/i)?.[1] || fallbackName
      const link = document.createElement('a')
      link.href = URL.createObjectURL(blob)
      link.download = filename
      document.body.append(link)
      link.click()
      link.remove()
      window.setTimeout(() => URL.revokeObjectURL(link.href), 0)
      setMessage(`${filename} downloaded.`)
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'The file could not be downloaded.')
    } finally {
      setBusy(false)
    }
  }

  async function restoreBackup(event) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    if (file.size > MAX_FILE_BYTES) {
      setError('Backup files must be 20 MB or smaller.')
      return
    }
    if (!window.confirm('Restoring replaces all current Chemist Shop records for this shop. This cannot be undone. Continue?')) {
      return
    }

    setBusy(true)
    setError('')
    setMessage('')
    try {
      const response = await fetch('/api/owner/data/backup/restore', {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrfToken },
        body: await file.text(),
      })
      if (!response.ok) throw await apiError(response, 'Backup could not be restored.')
      setMessage('Backup restored. The previous shop data was replaced.')
      onDataChanged()
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'The backup could not be restored.')
    } finally {
      setBusy(false)
    }
  }

  async function importCsv(event) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    if (file.size > MAX_FILE_BYTES) {
      setError('CSV files must be 20 MB or smaller.')
      return
    }

    setBusy(true)
    setError('')
    setMessage('')
    try {
      const response = await fetch('/api/owner/data/import', {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'text/csv', 'X-CSRF-TOKEN': csrfToken },
        body: await file.arrayBuffer(),
      })
      const result = await response.json()
      if (!response.ok) {
        const rowErrors = result.problems?.map((problem) => `Row ${problem.row}: ${problem.message}`).join('\n')
        throw rowErrors
          ? new Error(rowErrors)
          : await apiError(response, 'CSV import failed.', result)
      }
      setMessage(`Imported ${result.importedMedicines} medicine(s) and ${result.importedBatches} stock batch(es).`)
      onDataChanged()
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'The CSV file could not be imported.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="data-tools">
      <header className="section-heading">
        <div>
          <p className="eyebrow">OWNER TOOLS</p>
          <h2>Backups and spreadsheet import</h2>
        </div>
      </header>

      <article className="data-tool">
        <h3>Shop data backup</h3>
        <p>
          Download a plain, unencrypted copy of this shop’s medicines, stock, bills,
          payments, returns and corrections. Keycloak accounts are not included.
          Keep the file somewhere protected by your Windows account.
        </p>
        <div className="data-actions">
          <button type="button" className="check-button" onClick={() => downloadFile(
            '/api/owner/data/backup',
            'chemist-shop-backup.json',
          )} disabled={busy}>
            Download backup
          </button>
          <button type="button" className="secondary-button" onClick={() => backupInput.current?.click()} disabled={busy || !csrfToken}>
            Restore backup
          </button>
          <input ref={backupInput} type="file" accept=".json,application/json" hidden onChange={restoreBackup} />
        </div>
        <p className="service-description">
          Restore replaces all current Chemist Shop records for this shop. It is
          transactional: if validation or restore fails, the current data stays intact.
        </p>
        <p className="service-description" role="status">{backupStatus}</p>
        <p className="service-description">
          Automatic JSON backups run daily at 11:05 pm and weekly on Sunday at 11:10 pm.
          The system keeps 14 daily and 8 weekly copies on the configured second drive or USB.
          Run <code>.\scripts\Update-ChemistShop.ps1</code> before updates to create a database backup first.
        </p>
      </article>

      <article className="data-tool">
        <h3>Import medicines and opening stock</h3>
        <p>
          Fill one CSV row per stock batch. Rows for the same supplier bill are
          combined into one confirmed purchase. Existing medicines are reused only
          when all four medicine details match; ambiguous duplicate matches are rejected.
          The complete file is checked before anything is saved.
        </p>
        <div className="data-actions">
          <button type="button" className="secondary-button" onClick={() => downloadFile(
            '/api/owner/data/import/template',
            'chemist-shop-import-template.csv',
          )} disabled={busy}>
            Download CSV template
          </button>
          <button type="button" className="check-button" onClick={() => csvInput.current?.click()} disabled={busy || !csrfToken}>
            Import CSV
          </button>
          <input ref={csvInput} type="file" accept=".csv,text/csv" hidden onChange={importCsv} />
        </div>
        <p className="service-description">
          New medicines default to no loose-unit sales and a minimum stock level of zero.
          CSV dates use YYYY-MM-DD; prices allow up to two decimal places. Import is
          all-or-nothing, including stock receipt.
        </p>
      </article>

      {message && <p className="catalog-status" role="status">{message}</p>}
      {error && <pre className="error-message data-error" role="alert">{error}</pre>}
    </section>
  )
}

export default DataManagement
