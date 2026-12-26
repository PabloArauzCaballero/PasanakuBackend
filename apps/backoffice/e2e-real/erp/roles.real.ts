import { readFileSync } from 'node:fs'
import { randomUUID } from 'node:crypto'
import { expect, test, type Page } from '@playwright/test'
import { leerCatalogoDeRoles } from '../../src/app/nucleo/catalogo-de-roles.pruebas'
import { abrirComo, bien, masFilas, pedir, personas, type Persona } from './apoyo'

/**
 * El ciclo entero con los permisos EXACTOS de cada rol sembrado, contra el ERP real: Contabilidad carga, aprueba y anula
 * facturas; Tesorería (y Finance Manager) paga, cobra y anula pagos y cuentas. Nadie junta los permisos de otro.
 */
const CARPETA = '../../.playwright/backoffice/visual/e14/real'
const { tokenDe } = leerCatalogoDeRoles(readFileSync('../../sql/60_semillas/10-roles-y-permisos.sql', 'utf8'))
const [id1, id2, id3, id4] = personas(4)
const conRol = (id: string, rol: string): Persona => ({ id, permisos: tokenDe(rol) })
const carga = conRol(id1!, 'CONTABILIDAD')
const aprueba = conRol(id2!, 'CONTABILIDAD')

const factura = async (marca: string) => {
  const t = await bien(carga, 'POST', '/erp/terceros', { tipo: 'AMBOS', razonSocial: `Imprenta de ensayo ${marca}`, numeroDocumento: `DOC-${marca}` })
  const f = await bien(carga, 'POST', '/erp/facturas-de-proveedor', { terceroComercialId: t['terceroComercialId'], numeroFactura: `F-${marca}`, fechaEmision: '2026-12-20', fechaVencimiento: '2027-01-20', monto: '320.00', moneda: 'BOB' })
  return { id: String(f['facturaProveedorId']), numero: `F-${marca}`, tercero: String(t['terceroComercialId']) }
}
const marcaNueva = () => randomUUID().slice(0, 6).toUpperCase()
const fila = (page: Page, texto: string) => page.getByRole('row').filter({ hasText: texto })
const pestana = (page: Page, nombre: string) => page.getByRole('tab', { name: nombre }).click()
const estado = async (quien: Persona, id: string) => ((await bien(quien, 'GET', '/erp/facturas-de-proveedor?limite=100'))['items'] as { facturaProveedorId: string; estado: string }[]).find((f) => f.facturaProveedorId === id)?.estado

async function confirmarAnulacion(page: Page, texto: string): Promise<void> {
  await pestana(page, 'Anulaciones')
  await fila(page, texto).getByRole('button', { name: /Confirmar/ }).click()
  await page.getByRole('button', { name: 'Confirmar la anulación', exact: true }).click()
  await expect(page.getByText('Listo')).toBeVisible()
}

for (const rol of ['TESORERIA', 'FINANCE_MANAGER']) {
  test(`Contabilidad carga y aprueba; ${rol} paga y anula el pago; Contabilidad anula la factura`, async ({ browser }) => {
    const paga = conRol(id3!, rol)
    const otraDeTesoreria = conRol(id4!, rol)
    const f = await factura(marcaNueva())
    expect(await estado(paga, f.id), 'quien paga no lee lo que espera aprobación').toBeUndefined()
    for (const ajena of ['/erp/ordenes-de-compra', '/erp/proveedores']) expect((await pedir(paga, 'GET', ajena)).estado).toBe(403)

    const b = await abrirComo(browser, aprueba, '/contabilidad/compras')
    await pestana(b.page, 'Facturas de proveedor')
    await masFilas(b.page, 'Estado de la factura')
    await fila(b.page, f.numero).getByRole('button', { name: /Aprobar/ }).click()
    await b.page.getByRole('button', { name: 'Aprobar la factura', exact: true }).click()
    await expect(b.page.getByText('ya se puede pagar')).toBeVisible()
    await expect(fila(b.page, f.numero).getByRole('button', { name: /Registrar el pago/ })).toHaveCount(0)

    const t = await abrirComo(browser, paga, '/tablero')
    await t.page.getByRole('link', { name: 'Contabilidad' }).first().click()
    await t.page.getByRole('link', { name: 'Compras y cuentas por pagar' }).first().click()
    await expect(t.page.getByRole('tab')).toHaveText(['Facturas de proveedor', 'Anulaciones'])
    await masFilas(t.page, 'Estado de la factura')
    await expect(t.page.getByRole('button', { name: /Aprobar|Pedir anulación: Factura/ })).toHaveCount(0)
    await fila(t.page, f.numero).getByRole('button', { name: /Registrar el pago/ }).click()
    const pago = t.page.getByRole('dialog')
    for (const nada of ['', '0']) {
      await pago.getByLabel('Monto a pagar').fill(nada)
      await pago.getByRole('button', { name: /Registrar el pago/ }).click()
      await expect(pago.getByText('Escribí un monto mayor que cero')).toBeVisible()
    }
    const deCero = await pedir(paga, 'POST', `/erp/facturas-de-proveedor/${f.id}/pagos`, { monto: '0.00', moneda: 'BOB', formaPago: 'TRANSFERENCIA', numeroComprobante: `C-${f.numero}` })
    expect([deCero.estado, deCero.json['codigo']]).toEqual([422, 'AP-CU103-10'])
    const deContabilidad = await pedir(aprueba, 'POST', `/erp/facturas-de-proveedor/${f.id}/pagos`, { monto: '1.00', moneda: 'BOB', formaPago: 'TRANSFERENCIA', numeroComprobante: `A-${f.numero}` })
    expect(deContabilidad.estado).toBe(403)
    await pago.getByLabel('Monto a pagar').fill('320.00')
    await pago.getByLabel(/Número de la transferencia|[Cc]omprobante/).first().fill(`T-${f.numero}`)
    await pago.getByRole('button', { name: /Registrar el pago/ }).click()
    await expect(t.page.getByText('Pago registrado')).toBeVisible()
    expect(await estado(paga, f.id)).toBe('PAGADA')
    await t.page.screenshot({ path: `${CARPETA}/rol-${rol}.png` })

    await fila(t.page, f.numero).getByRole('button', { name: /^Pagos / }).click()
    await t.page.getByRole('button', { name: /Pedir anulación: Pago de/ }).click()
    const d = t.page.getByRole('dialog', { name: /Pedir la anulación/ })
    await d.getByText('Nunca salió del banco').click()
    await d.getByLabel('Motivo').fill('El banco la rechazó')
    await d.getByRole('button', { name: 'Pedir anulación' }).click()
    await expect(d).toHaveCount(0)

    const o = await abrirComo(browser, otraDeTesoreria, '/contabilidad/compras')
    await confirmarAnulacion(o.page, f.numero)
    expect(await estado(paga, f.id)).toBe('APROBADA')

    await bien(carga, 'POST', `/erp/facturas-de-proveedor/${f.id}/anulacion`, { motivo: 'Proveedor equivocado' })
    expect((await pedir(paga, 'POST', `/erp/facturas-de-proveedor/${f.id}/anulacion/resolucion`, { resultado: 'CONFIRMADA' })).estado).toBe(403)
    await confirmarAnulacion(b.page, f.numero)
    expect(await estado(carga, f.id)).toBe('ANULADA')
    expect([...b.errores, ...t.errores, ...o.errores]).toEqual([])
  })

  test(`${rol}: abre una cuenta por cobrar, la cobra una vez, y anula entre dos la que se abrió mal`, async ({ browser }) => {
    const [una, otra] = [conRol(id3!, rol), conRol(id4!, rol)]
    const f = await factura(marcaNueva())
    const abrir = (monto: string) => bien(una, 'POST', '/erp/cuentas-por-cobrar', { origenTipo: 'VENTA_SERVICIO', origenId: randomUUID(), terceroComercialId: f.tercero, monto, moneda: 'BOB', fechaVencimiento: '2099-01-20' })
    const nombre = `Imprenta de ensayo ${f.numero.slice(2)}`
    await abrir('45.00')
    const u = await abrirComo(browser, una, '/contabilidad/cobros')
    await masFilas(u.page, 'Estado de la cuenta')
    await fila(u.page, nombre).getByRole('button', { name: /Pedir anulación/ }).click()
    const d = u.page.getByRole('dialog', { name: /Pedir la anulación/ })
    await d.getByLabel('Motivo').fill('Cliente equivocado')
    await d.getByRole('button', { name: 'Pedir anulación' }).click()
    await expect(d).toHaveCount(0)
    await expect(fila(u.page, nombre)).toContainText('Alguien pidió anular esta cuenta')
    await pestana(u.page, 'Anulaciones')
    await expect(fila(u.page, nombre).getByRole('button', { name: /Confirmar/ })).toHaveCount(0)

    const o = await abrirComo(browser, otra, '/contabilidad/cobros')
    await confirmarAnulacion(o.page, nombre)
    await pestana(o.page, 'Cuentas')
    await masFilas(o.page, 'Estado de la cuenta')
    await expect(fila(o.page, nombre)).toContainText('Anulada')
    await o.page.screenshot({ path: `${CARPETA}/cuenta-anulada-${rol}.png` })

    const buena = String((await abrir('60.00'))['cuentaPorCobrarId'])
    const propio = await pedir(una, 'POST', `/erp/cuentas-por-cobrar/${buena}/cobros`, { monto: '60.00', formaCobro: 'TRANSFERENCIA' })
    expect([propio.estado, propio.json['codigo']]).toEqual([422, 'AP-CU104-05'])
    await bien(otra, 'POST', `/erp/cuentas-por-cobrar/${buena}/cobros`, { monto: '60.00', formaCobro: 'TRANSFERENCIA' })
    const conCobro = await pedir(una, 'POST', `/erp/cuentas-por-cobrar/${buena}/anulacion`, { motivo: 'Tarde' })
    expect([conCobro.estado, conCobro.json['codigo']]).toEqual([422, 'AP-CU210-03'])
    expect([...u.errores, ...o.errores]).toEqual([])
  })
}

for (const rol of ['AUDITOR_INTERNO', 'SOPORTE']) {
  test(`${rol}: no abre Compras ni Cobros, y el servidor le niega pagar`, async ({ browser }) => {
    const p = conRol(id4!, rol)
    const { page } = await abrirComo(browser, p, '/contabilidad/compras')
    await expect(page).toHaveURL(/\/tablero/)
    expect((await pedir(p, 'POST', `/erp/facturas-de-proveedor/${randomUUID()}/pagos`, { monto: '1.00', moneda: 'BOB', formaPago: 'CHEQUE', numeroComprobante: 'X' })).estado).toBe(403)
  })
}
