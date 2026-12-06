import { useEffect, useRef } from 'react'

function amountInCents(amount) {
  const [whole, fraction = ''] = String(amount).split('.')
  return Number(whole) * 100 + Number(`${fraction}00`.slice(0, 2))
}

function formatCents(cents) {
  return `${Math.trunc(cents / 100)}.${String(cents % 100).padStart(2, '0')}`
}

function PrintableBill({ billView, onClose }) {
  const printStarted = useRef(false)

  useEffect(() => {
    if (!billView || printStarted.current) return undefined

    printStarted.current = true
    const closeAfterPrint = () => {
      printStarted.current = false
      onClose()
    }
    window.addEventListener('afterprint', closeAfterPrint, { once: true })
    window.print()

    return () => window.removeEventListener('afterprint', closeAfterPrint)
  }, [billView, onClose])

  if (!billView) return null

  const { bill, items, payment } = billView

  return (
    <article className="printable-bill" aria-label="Printable bill">
      <header className="invoice-header">
        <p className="eyebrow">CHEMIST SHOP</p>
        <h1>Sales bill</h1>
        <p>Bill number: <strong>{bill.billNumber}</strong></p>
        <p>Issued: {new Date(bill.confirmedAt).toLocaleString()}</p>
      </header>

      <table className="invoice-items">
        <thead>
          <tr>
            <th>Medicine</th>
            <th>Batch</th>
            <th>Quantity</th>
            <th>Unit price</th>
            <th>Amount</th>
          </tr>
        </thead>
        <tbody>
          {items.map((item) => (
            <tr key={item.id}>
              <td>{item.medicineName}</td>
              <td>{item.batchNumber}</td>
              <td>
                {!item.saleUnitsRecorded && `${item.quantity} unit(s) · pack/loose type not recorded`}
                {item.saleUnitsRecorded && (
                  <>
                {item.packQuantity > 0 && `${item.packQuantity} pack(s)`}
                {item.packQuantity > 0 && item.looseQuantity > 0 && ' + '}
                {item.looseQuantity > 0 && `${item.looseQuantity} loose unit(s)`}
                  </>
                )}
              </td>
              <td>{formatCents(amountInCents(item.unitPrice))}</td>
              <td>{formatCents(amountInCents(item.lineTotal))}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr>
            <th colSpan="4">Total paid</th>
            <th>{formatCents(amountInCents(payment?.amount ?? bill.total))}</th>
          </tr>
        </tfoot>
      </table>

      <p className="invoice-payment">
        Payment: {payment?.paymentMethod ?? bill.paymentMethod}
      </p>
      <p className="invoice-footer">Thank you.</p>
    </article>
  )
}

export default PrintableBill
