import { randomUUID } from 'node:crypto'
import { expect, test, type Page } from '@playwright/test'
import { abrirComo, bien, masFilas, pedir, personas, type Persona } from './apoyo'

/** CU-210 · anular entre dos personas, contra el ERP real: cada una en su navegador, con su token. */
const CARPETA = '../../.playwright/backoffice/visual/e14/real'
const TODO = ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_PAGAR', 'CONTABILIDAD_ERP_REPORTES']
const [idAna, idBeto, idCaro, idDario] = personas(4)
const ana: Persona = { id: idAna!, permisos: TODO }
const beto: Persona = { id: idBeto!, permisos: TODO }
const caro: Persona = { id: idCaro!, permisos: TODO }
const dario: Persona = { id: idDario!, permisos: TODO }

/** Una factura aprobada: la carga Ana y la aprueba Beto. */
async function facturaAprobada(): Promise<{ id: string; numero: string }> {
  const marca = randomUUID().slice(0, 6).toUpperCase()
  const tercero = await bien(ana, 'POST', '/erp/terceros', { tipo: 'PROVEEDOR', razonSocial: `Imprenta de ensayo ${marca}`, numeroDocumento: `DOC-${marca}` })
  const numero = `F-${marca}`
  const f = await bien(ana, 'POST', '/erp/facturas-de-proveedor', { terceroComercialId: tercero['terceroComercialId'], numeroFactura: numero, fechaEmision: '2026-12-20', fechaVencimiento: '2027-01-20', monto: '1250.50', moneda: 'BOB' })
  const id = String(f['facturaProveedorId'])
  await bien(beto, 'POST', `/erp/facturas-de-proveedor/${id}/aprobacion`)
  return { id, numero }
}
const estado = async (id: string) => ((await bien(ana, 'GET', '/erp/facturas-de-proveedor?limite=100'))['items'] as { facturaProveedorId: string; estado: string; saldoPendiente: { monto: string }; anulacionPendiente: boolean }[]).find((f) => f.facturaProveedorId === id)!
const cola = (page: Page) => page.getByRole('tab', { name: 'Anulaciones' }).click()
const fila = (page: Page, numero: string) => page.getByRole('row').filter({ hasText: numero })

async function pedirEnPantalla(page: Page, numero: string): Promise<void> {
  await page.getByRole('tab', { name: 'Facturas de proveedor' }).click()
  await masFilas(page, 'Estado de la factura')
  await page.getByRole('button', { name: `Pedir anulación: Factura ${numero}` }).click()
  const d = page.getByRole('dialog')
  await d.getByLabel('Motivo').fill('Cargada dos veces')
  await d.getByRole('button', { name: 'Pedir anulación' }).click()
  await expect(d).toHaveCount(0)
}

test('pedir y confirmar: quien la pidió no la puede confirmar, otra persona sí', async ({ browser }) => {
  const f = await facturaAprobada()
  const a = await abrirComo(browser, ana, '/contabilidad/compras')
  await pedirEnPantalla(a.page, f.numero)
  await expect(fila(a.page, f.numero)).toContainText('Alguien pidió anular esta factura')
  await cola(a.page)
  await expect(fila(a.page, f.numero).getByRole('button', { name: /Retirar/ })).toBeVisible()
  await expect(fila(a.page, f.numero).getByRole('button', { name: /Confirmar/ })).toHaveCount(0)
  const propia = await pedir(ana, 'POST', `/erp/facturas-de-proveedor/${f.id}/anulacion/resolucion`, { resultado: 'CONFIRMADA' })
  console.log('Ana confirma la suya →', propia.estado, propia.json['codigo'])
  expect(propia.estado).toBe(422)
  const pago = await pedir(caro, 'POST', `/erp/facturas-de-proveedor/${f.id}/pagos`, { monto: '1250.50', moneda: 'BOB', formaPago: 'TRANSFERENCIA', numeroComprobante: `T-${f.numero}` })
  console.log('pagar con la anulación pendiente →', pago.estado, pago.json['codigo'])
  expect(pago.estado).toBe(422)

  const b = await abrirComo(browser, beto, '/contabilidad/compras')
  await cola(b.page)
  await fila(b.page, f.numero).getByRole('button', { name: /Confirmar/ }).click()
  await b.page.getByRole('button', { name: 'Confirmar la anulación', exact: true }).click()
  await expect(b.page.getByText('Listo')).toBeVisible()
  await expect(fila(b.page, f.numero)).toHaveCount(0)
  await b.page.screenshot({ path: `${CARPETA}/confirmada.png` })
  expect((await estado(f.id)).estado).toBe('ANULADA')
  expect([...a.errores, ...b.errores]).toEqual([])
})

test('descartar: la factura vuelve a estar vigente y se puede pagar', async ({ browser }) => {
  const f = await facturaAprobada()
  await bien(ana, 'POST', `/erp/facturas-de-proveedor/${f.id}/anulacion`, { motivo: 'Me equivoqué' })
  const b = await abrirComo(browser, beto, '/contabilidad/compras')
  await cola(b.page)
  await fila(b.page, f.numero).getByRole('button', { name: /Descartar/ }).click()
  await b.page.getByRole('button', { name: 'Dejarlo vigente', exact: true }).click()
  await expect(b.page.getByText('Listo')).toBeVisible()
  expect((await estado(f.id)).anulacionPendiente).toBe(false)
  await bien(caro, 'POST', `/erp/facturas-de-proveedor/${f.id}/pagos`, { monto: '1250.50', moneda: 'BOB', formaPago: 'TRANSFERENCIA', numeroComprobante: `T-${f.numero}` })
  expect((await estado(f.id)).estado).toBe('PAGADA')
})

test('un pago: lo pide Darío, no lo confirma quien pagó, y al confirmarse la factura recupera su saldo una vez', async ({ browser }) => {
  const f = await facturaAprobada()
  await bien(caro, 'POST', `/erp/facturas-de-proveedor/${f.id}/pagos`, { monto: '1250.50', moneda: 'BOB', formaPago: 'TRANSFERENCIA', numeroComprobante: `T-${f.numero}` })
  const d = await abrirComo(browser, dario, '/contabilidad/compras')
  await d.page.getByRole('tab', { name: 'Facturas de proveedor' }).click()
  await masFilas(d.page, 'Estado de la factura')
  await d.page.getByRole('button', { name: `Pagos Factura ${f.numero}` }).click()
  await d.page.getByRole('button', { name: /Pedir anulación: Pago de/ }).click()
  const dialogo = d.page.getByRole('dialog', { name: /Pedir la anulación/ })
  await dialogo.getByText('Salió y volvió').click()
  await dialogo.getByLabel(/Número de la devolución/).fill(`DEV-${f.numero}`)
  await dialogo.getByLabel('Motivo').fill('El banco la devolvió')
  await dialogo.getByRole('button', { name: 'Pedir anulación' }).click()
  await expect(dialogo).toHaveCount(0)
  expect((await estado(f.id)).estado).toBe('PAGADA')

  const c = await abrirComo(browser, caro, '/contabilidad/compras')
  await cola(c.page)
  await fila(c.page, f.numero).getByRole('button', { name: /Confirmar/ }).click()
  await c.page.getByRole('button', { name: 'Confirmar la anulación', exact: true }).click()
  await expect(c.page.getByRole('alert').first()).toBeVisible()
  await c.page.screenshot({ path: `${CARPETA}/quien-pago-no-confirma.png` })
  console.log('Caro, que pagó, confirma →', (await c.page.getByRole('alert').first().innerText()).replace(/\s+/g, ' '))
  expect((await estado(f.id)).estado).toBe('PAGADA')

  const b = await abrirComo(browser, beto, '/contabilidad/compras')
  await cola(b.page)
  await fila(b.page, f.numero).getByRole('button', { name: /Confirmar/ }).click()
  await b.page.getByRole('button', { name: 'Confirmar la anulación', exact: true }).click()
  await expect(b.page.getByText('Listo')).toBeVisible()
  const fin = await estado(f.id)
  expect([fin.estado, fin.saldoPendiente.monto]).toEqual(['APROBADA', '1250.50'])
})

test('dos confirmaciones a la vez: vale una sola y a la otra persona se le dice', async ({ browser }) => {
  const f = await facturaAprobada()
  await bien(ana, 'POST', `/erp/facturas-de-proveedor/${f.id}/anulacion`, { motivo: 'Cargada dos veces' })
  const dos = [await abrirComo(browser, beto, '/contabilidad/compras'), await abrirComo(browser, dario, '/contabilidad/compras')]
  for (const { page } of dos) {
    await cola(page)
    await fila(page, f.numero).getByRole('button', { name: /Confirmar/ }).click()
  }
  const respuestas = await Promise.all(dos.map(async ({ page }) => {
    const r = page.waitForResponse((x) => x.url().endsWith('/anulacion/resolucion'))
    await page.getByRole('button', { name: 'Confirmar la anulación', exact: true }).click()
    return (await r).status()
  }))
  console.log('dos a la vez →', respuestas)
  expect(respuestas.filter((r) => r < 300)).toHaveLength(1)
  const perdio = dos[respuestas.findIndex((r) => r >= 300)]!.page
  await expect(perdio.getByRole('alert').first()).toBeVisible()
  console.log('a quien llegó segundo →', (await perdio.getByRole('alert').first().innerText()).replace(/\s+/g, ' '))
  await perdio.screenshot({ path: `${CARPETA}/llego-segundo.png` })
  await expect(fila(perdio, f.numero), 'la fila ya resuelta no queda ofreciendo confirmar').toHaveCount(0)
  expect((await estado(f.id)).estado).toBe('ANULADA')
})
