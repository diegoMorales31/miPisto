import { describe, expect, it } from 'vitest'
import { payeeName } from './payee'

const name = (description: string, merchant: string | null = null) => payeeName({ description, merchant })

describe('payeeName', () => {
  it.each([
    ['PAGO MOVIL EN CIEN MONTADITOS, SANTANDER ES, TARJ. :*123456', 'CIEN MONTADITOS'],
    ['PAGO MOVIL EN BAR 100, MADRID ES, TARJ. :*123456', 'BAR 100'],
    ['COMPRA INTERNET EN WWW CINESA ES, BARCELONA ES, TARJ. :*123456', 'CINESA'],
    ['COMPRA WWW.AMAZON* B12CD34EF, LUXEMBOURG, TARJETA ****1111 , COMISION 0,00', 'AMAZON'],
    ['COMPRA ANTHROPIC* CLAUDE SUB, DUBLIN 2, TARJETA ****1111 , COMISION 0,00', 'ANTHROPIC'],
    ['COMPRA MGP*Vinted, Vilnius, TARJETA ****1111 , COMISION 0,00', 'Vinted'],
    ['COMPRA APPLE.COM/ES, MADRID, TARJETA ****1111 , COMISION 0,00', 'APPLE'],
    ['COMPRA Cabify ES 1234abc56De7, Madrid, TARJETA ****1111 , COMISION 0,00', 'Cabify'],
    ['DEVOLUCION COMPRA EN NEWYORKER, MADRID, TARJETA ****1111 , COMISION 0,00', 'NEWYORKER'],
  ])('keeps only the shop of a card payment: %s', (text, expected) => {
    expect(name(text)).toBe(expected)
  })

  it.each([
    ['BIZUM DE Ana Prueba CONCEPTO Desayuno', 'Ana Prueba'],
    ['BIZUM A FAVOR DE Ana Prueba CONCEPTO: Cena', 'Ana Prueba'],
    ['TRANSFERENCIA INMEDIATA A FAVOR DE Ana Prueba', 'Ana Prueba'],
    ['TRANSFERENCIA DE EMPRESA DEMO, CONCEPTO Nomina. Diciembre.', 'EMPRESA DEMO'],
    ['RECIBO SEGUROS DEMO Nº RECIBO 1234 5678 REF. MANDATO 1234567890', 'SEGUROS DEMO'],
    ['INGRESO  EN CAJERO AUTOMATICO 1234 EL 01/12/2026 A LAS 10:00. PAN: ****1111..', 'Cash deposit'],
  ])('keeps only who it was with: %s', (text, expected) => {
    expect(name(text)).toBe(expected)
  })

  it('prefers the merchant when the bank sends it', () => {
    expect(name('COMPRA TARJ. 5402XXXX1234 MERCADONA VALENCIA', 'MERCADONA')).toBe('MERCADONA')
  })

  it.each(['IMPUESTO: 2026 TASAS DEL TESORO.', 'COMPRA TARJ. ****1234 LIDL', 'RECIBO ALQUILER PISO'])(
    'leaves other formats as they are: %s',
    (text) => expect(name(text)).toBe(text),
  )
})
