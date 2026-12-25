import { randomUUID } from 'node:crypto'
import { expect, test } from '@playwright/test'
import { abrirComo, bien, personas, type Persona } from './apoyo'

/**
 * El ERP arrancado con APORTAYA_ERP_DINERO_HABILITADO=false, como en producción: la pantalla lo dice y no ofrece pagar ni cobrar.
 * Se corre aparte, con ERP_REAL_DINERO=no.
 */
if (process.env['ERP_REAL_DINERO'] === 'no') {
  const [idAna, idBeto, idCaro] = personas(3)
  const TODO = ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_PAGAR', 'CONTABILIDAD_ERP_COBRAR']
  const quien = (id: string): Persona => ({ id, permisos: TODO })

  test('sin pagos ni cobros habilitados, se dice qué se puede hacer y no hay botón', async ({ browser }) => {
    const marca = randomUUID().slice(0, 6).toUpperCase()
    const t = await bien(quien(idAna!), 'POST', '/erp/terceros', { tipo: 'AMBOS', razonSocial: `Imprenta de ensayo ${marca}`, numeroDocumento: `DOC-${marca}` })
    const f = await bien(quien(idAna!), 'POST', '/erp/facturas-de-proveedor', { terceroComercialId: t['terceroComercialId'], numeroFactura: `F-${marca}`, fechaEmision: '2026-12-20', fechaVencimiento: '2027-01-20', monto: '90.00', moneda: 'BOB' })
    await bien(quien(idBeto!), 'POST', `/erp/facturas-de-proveedor/${String(f['facturaProveedorId'])}/aprobacion`)
    await bien(quien(idAna!), 'POST', '/erp/cuentas-por-cobrar', { origenTipo: 'VENTA_SERVICIO', origenId: randomUUID(), terceroComercialId: t['terceroComercialId'], monto: '45.00', moneda: 'BOB', fechaVencimiento: '2099-01-20' })

    for (const [nombre, ancho] of [['escritorio', 1280], ['movil', 390]] as const) {
      const { page, errores } = await abrirComo(browser, quien(idCaro!), '/contabilidad/compras')
      await page.setViewportSize({ width: ancho, height: 900 })
      await page.getByRole('tab', { name: 'Facturas de proveedor' }).click()
      await expect(page.getByRole('row').filter({ hasText: `F-${marca}` })).toContainText('En este ambiente todavía no se registran pagos')
      await expect(page.getByRole('button', { name: /Registrar el pago|^Pagos / })).toHaveCount(0)
      await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/real/sin-pagos.${nombre}.png` })
      await page.evaluate(() => { history.pushState({}, '', '/contabilidad/cobros'); window.dispatchEvent(new PopStateEvent('popstate')) })
      await expect(page.getByRole('row').filter({ hasText: marca })).toContainText('En este ambiente todavía no se registran cobros')
      await expect(page.getByRole('button', { name: /Registrar el cobro/ })).toHaveCount(0)
      await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/real/sin-cobros.${nombre}.png` })
      expect(errores).toEqual([])
    }
  })
}
