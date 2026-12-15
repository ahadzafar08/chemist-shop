import { useEffect, useState } from 'react'
import { apiError } from './apiError'
import './Reports.css'

function localDate() {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function csvCell(value) {
  const text = value == null ? '' : String(value)
  const safeText = /^[=+\-@\t\r]/.test(text) ? `'${text}` : text
  return `"${safeText.replaceAll('"', '""')}"`
}

function downloadCsv(filename, headers, rows) {
  const content = [headers, ...rows]
    .map((row) => row.map(csvCell).join(','))
    .join('\r\n')
  const url = URL.createObjectURL(new Blob([`\uFEFF${content}`], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.append(link)
  link.click()
  link.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 0)
}

async function getJson(url, label) {
  const response = await fetch(url, { credentials: 'same-origin' })
  if (!response.ok) throw await apiError(response, `${label} could not be loaded.`)
  return response.json()
}

function Reports() {
  const [date, setDate] = useState(localDate)
  const [month, setMonth] = useState(localDate().slice(0, 7))
  const [reports, setReports] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    const [year, monthNumber] = month.split('-')
    Promise.all([
      getJson(`/api/owner/reports/daily-summary?date=${date}`, 'Daily sales summary'),
      getJson(`/api/owner/reports/sales-by-item?date=${date}`, 'Sales by item'),
      getJson('/api/owner/reports/low-stock', 'Low-stock report'),
      getJson(`/api/owner/reports/returns?date=${date}`, 'Returns report'),
      getJson(`/api/owner/reports/monthly-totals?year=${year}&month=${Number(monthNumber)}`, 'Monthly totals'),
    ])
      .then(([daily, salesByItem, lowStock, returns, monthly]) => {
        if (active) {
          setReports({ daily, salesByItem, lowStock, returns, monthly })
          setError('')
        }
      })
      .catch((requestError) => {
        if (active) {
          setError(requestError instanceof Error ? requestError.message : 'Reports could not be loaded.')
        }
      })
    return () => {
      active = false
    }
  }, [date, month])

  function printReports() {
    window.print()
  }

  return (
    <section className="reports-page reports-print-area" aria-labelledby="reports-heading">
      <header className="catalog-heading reports-no-print">
        <div>
          <p className="eyebrow">OWNER TOOLS</p>
          <h2 id="reports-heading">Shop reports</h2>
        </div>
        <button type="button" className="secondary-button" onClick={printReports} disabled={!reports}>
          Print / Save PDF
        </button>
      </header>

      <div className="report-filters reports-no-print">
        <label>
          Daily report date
          <input type="date" value={date} onChange={(event) => setDate(event.target.value)} />
        </label>
        <label>
          Month totals
          <input type="month" value={month} onChange={(event) => setMonth(event.target.value)} />
        </label>
      </div>

      {error && <p className="error-message" role="alert">{error}</p>}
      {reports && (
        <>
          <article className="report-card">
            <div className="report-title">
              <h3>Daily sales summary · {reports.daily.date}</h3>
              <button
                type="button"
                className="secondary-button reports-no-print"
                onClick={() => downloadCsv('daily-sales-summary.csv',
                  ['Date', 'Bills', 'Gross sales', 'Refunds', 'Net sales'], [[
                    reports.daily.date,
                    reports.daily.billCount,
                    reports.daily.grossSales,
                    reports.daily.refunds,
                    reports.daily.netSales,
                  ]])}
              >
                Export CSV
              </button>
            </div>
            <dl className="report-summary">
              <div><dt>Confirmed sales</dt><dd>{reports.daily.billCount}</dd></div>
              <div><dt>Gross sales</dt><dd>{reports.daily.grossSales}</dd></div>
              <div><dt>Refunds</dt><dd>{reports.daily.refunds}</dd></div>
              <div><dt>Net sales</dt><dd>{reports.daily.netSales}</dd></div>
            </dl>
          </article>

          <article className="report-card">
            <div className="report-title">
              <h3>Sales by item · {date}</h3>
              <button
                type="button"
                className="secondary-button reports-no-print"
                onClick={() => downloadCsv('sales-by-item.csv',
                  ['Date', 'Medicine', 'Units sold', 'Gross sales'],
                  reports.salesByItem.map((item) => [item.date, item.medicineName, item.unitsSold, item.grossSales]))}
              >
                Export CSV
              </button>
            </div>
            <div className="report-table-wrap">
              <table className="report-table">
                <thead><tr><th>Medicine</th><th>Units sold</th><th>Gross sales</th></tr></thead>
                <tbody>
                  {reports.salesByItem.map((item) => (
                    <tr key={item.medicineName}>
                      <td>{item.medicineName}</td><td>{item.unitsSold}</td><td>{item.grossSales}</td>
                    </tr>
                  ))}
                  {reports.salesByItem.length === 0 && <tr><td colSpan="3">No sales for this date.</td></tr>}
                </tbody>
              </table>
            </div>
          </article>

          <article className="report-card">
            <div className="report-title">
              <h3>Low stock</h3>
              <button
                type="button"
                className="secondary-button reports-no-print"
                onClick={() => downloadCsv('low-stock.csv',
                  ['Medicine', 'Strength', 'Available units', 'Minimum units'],
                  reports.lowStock.map((item) => [
                    item.medicineName, item.strength, item.availableUnits, item.minimumStockQuantity,
                  ]))}
              >
                Export CSV
              </button>
            </div>
            <div className="report-table-wrap">
              <table className="report-table">
                <thead><tr><th>Medicine</th><th>Strength</th><th>Available units</th><th>Minimum units</th></tr></thead>
                <tbody>
                  {reports.lowStock.map((item) => (
                    <tr key={`${item.medicineName}-${item.strength}`}>
                      <td>{item.medicineName}</td><td>{item.strength}</td>
                      <td>{item.availableUnits}</td><td>{item.minimumStockQuantity}</td>
                    </tr>
                  ))}
                  {reports.lowStock.length === 0 && <tr><td colSpan="4">No medicines are below minimum stock.</td></tr>}
                </tbody>
              </table>
            </div>
          </article>

          <article className="report-card">
            <div className="report-title">
              <h3>Returns · {date}</h3>
              <button
                type="button"
                className="secondary-button reports-no-print"
                onClick={() => downloadCsv('returns.csv',
                  ['Returned at', 'Bill number', 'Medicine', 'Units', 'Refund', 'Reason', 'Returned by'],
                  reports.returns.map((item) => [
                    item.returnedAt, item.billNumber, item.medicineName, item.quantity,
                    item.refundAmount, item.reason, item.returnedBy,
                  ]))}
              >
                Export CSV
              </button>
            </div>
            <div className="report-table-wrap">
              <table className="report-table">
                <thead><tr><th>Bill</th><th>Medicine</th><th>Units</th><th>Refund</th><th>Reason</th></tr></thead>
                <tbody>
                  {reports.returns.map((item, index) => (
                    <tr key={`${item.billNumber}-${item.medicineName}-${index}`}>
                      <td>{item.billNumber}</td><td>{item.medicineName}</td><td>{item.quantity}</td>
                      <td>{item.refundAmount}</td><td>{item.reason}</td>
                    </tr>
                  ))}
                  {reports.returns.length === 0 && <tr><td colSpan="5">No returns for this date.</td></tr>}
                </tbody>
              </table>
            </div>
          </article>

          <article className="report-card">
            <div className="report-title">
              <h3>Month-end totals · {month}</h3>
              <button
                type="button"
                className="secondary-button reports-no-print"
                onClick={() => downloadCsv('month-end-totals.csv',
                  ['Month', 'Bills', 'Gross sales', 'Refunds', 'Net sales'], [[
                    month,
                    reports.monthly.billCount,
                    reports.monthly.grossSales,
                    reports.monthly.refunds,
                    reports.monthly.netSales,
                  ]])}
              >
                Export CSV
              </button>
            </div>
            <dl className="report-summary">
              <div><dt>Sales</dt><dd>{reports.monthly.billCount}</dd></div>
              <div><dt>Gross sales</dt><dd>{reports.monthly.grossSales}</dd></div>
              <div><dt>Refunds</dt><dd>{reports.monthly.refunds}</dd></div>
              <div><dt>Net sales</dt><dd>{reports.monthly.netSales}</dd></div>
            </dl>
          </article>
        </>
      )}
    </section>
  )
}

export default Reports
