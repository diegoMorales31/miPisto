import type { Transaction } from './types'

const CASH_DEPOSIT = /^INGRESO EN CAJERO\b/i
/** Card payments and their refunds; the shop ends at the first comma, before the town. */
const CARD_PAYMENT = /^(?:DEVOLUCI[OÓ]N (?:DE )?)?(?:PAGO M[OÓ]VIL EN|COMPRA(?: INTERNET)?(?: EN)?) (?!TARJ)([^,]+)/i
const BIZUM = /^BIZUM (?:A FAVOR DE|DE) (.+?)(?:,? CONCEPTO\b.*)?$/i
const TRANSFER = /^TRANSFERENCIA (?:INMEDIATA )?(?:A FAVOR DE|DE) (.+?)(?:,? CONCEPTO\b.*)?$/i
const RECEIPT = /^RECIBO (.+?) N[º°O]\.? RECIBO\b/i

/** Who was paid, or who paid, as short as possible. The bank's whole text when its format is not known. */
export function payeeName(t: Pick<Transaction, 'merchant' | 'description'>): string {
  if (t.merchant) return t.merchant
  const text = t.description.replace(/\s+/g, ' ').trim()
  if (CASH_DEPOSIT.test(text)) return 'Cash deposit'
  const shop = CARD_PAYMENT.exec(text)?.[1]
  if (shop) return shopName(shop) || text
  return (BIZUM.exec(text) ?? TRANSFER.exec(text) ?? RECEIPT.exec(text))?.[1].trim() || text
}

function shopName(raw: string): string {
  return withoutPaymentPrefix(raw.trim())
    .replace(/^WWW[. ](.+?)(?: ES)?$/i, '$1')
    .replace(/\.(?:com|es|net|org)(?:\/.*)?$/i, '')
    // An order code at the end: "Cabify ES 1234abc56De7".
    .replace(/(?: ES)? (?=\S*\d)(?=\S*[a-z])\S{8,}$/i, '')
    .trim()
}

/** "MGP*Vinted" is Vinted paid through MGP, but in "AMAZON* B12CD34" the shop comes first. */
function withoutPaymentPrefix(shop: string): string {
  const star = shop.indexOf('*')
  if (star < 0) return shop
  const before = shop.slice(0, star).trim()
  const after = shop.slice(star + 1)
  return before === '' || /^[^\s\d][^\d]*$/.test(after) ? after.trim() : before
}
