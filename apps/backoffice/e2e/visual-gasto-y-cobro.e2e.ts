import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** CU-103 y CU-104 · gasto sin asignar, quién no cobra y qué no asentó el libro, en 3 viewports × 2 temas. Red simulada declarada (regla 80.3.10). */
const VIEWPORTS = [{ nombre: 'movil', width: 390, height: 844 }, { nombre: 'tablet', width: 768, height: 1024 }, { nombre: 'escritorio', width: 1440, height: 900 }] as const
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const factura = (n: number, sinAsignar: boolean) => ({ facturaProveedorId: `f-${n}`, numeroFactura: `F-000${n}`, terceroComercialId: 't-1', terceroRazonSocial: 'Servicios Generales del Altiplano Sintético SA', ordenCompraId: 'o-1', fechaEmision: '2026-12-02', fechaVencimiento: '2099-01-02', estado: 'APROBADA', monto: bob('1240.50'), montoPagado: bob('0.00'), saldoPendiente: bob('1240.50'), aprobadaPorLaSesion: false, asientoContableId: n === 2 ? 'a-2' : null, sinAsignar })
const cuenta = (n: number, extra: object) => ({ cuentaPorCobrarId: `c-${n}`, origenTipo: 'VENTA_SERVICIO', origenId: 'x', terceroComercialId: 't-1', terceroRazonSocial: `Cliente Sintético ${n}`, fechaVencimiento: '2099-01-20', estado: 'PENDIENTE', monto: bob('300.00'), cobrado: bob('0.00'), saldoPendiente: bob('300.00'), ...extra })

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`gasto y cobro ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      await page.route('**/erp/facturas-de-proveedor?**', (r) => r.fulfill({ json: { items: [{ ...factura(1, true), ivaDeclarado: bob('161.27') }, { ...factura(2, false), estado: 'PAGADA_PARCIAL', montoPagado: bob('200.00'), saldoPendiente: bob('1040.50') }, { ...factura(3, false), estado: 'ANULADA', anulacionSinAsentar: true }] } }))
      await page.route('**/erp/ordenes-de-compra?**', (r) => r.fulfill({ json: { items: [] } }))
      await page.route('**/erp/cuentas-por-cobrar?**', (r) => r.fulfill({ json: { items: [cuenta(1, { abiertaPorLaSesion: true, sinAsentar: 1 }), cuenta(2, { sinAutor: true }), cuenta(3, { estado: 'COBRADA_PARCIAL', cobrado: bob('50.00'), saldoPendiente: bob('250.00'), sinAsentar: 3 }), cuenta(4, { estado: 'ANULADA', sinAsentar: 0, anulacionSinAsentar: true })] } }))
      await iniciarSesionDePrueba(page, ['CONTABILIDAD_ERP_PAGAR', 'CONTABILIDAD_ERP_COBRAR', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'])
      const mirar = async (nombre: string) => {
        expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
        expect(await page.locator('.desplazable').evaluate((m) => m.scrollWidth - m.clientWidth), 'las acciones no tapan importes ni estado').toBeLessThanOrEqual(0)
        await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/${nombre}.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      }
      await navegarSinRecargar(page, '/contabilidad/compras')
      await page.getByRole('tab', { name: 'Facturas de proveedor' }).click()
      await expect(page.getByText('Gasto sin asignar')).toHaveCount(1)
      await expect(page.getByText('Sin asentar', { exact: true })).toHaveCount(1)
      await expect(page.getByText('Anulación sin asentar')).toHaveCount(1)
      await mirar('sin-asignar')
      await navegarSinRecargar(page, '/contabilidad/cobros')
      await expect(page.getByText('Lo tiene que registrar otra persona')).toBeVisible()
      await expect(page.getByText('No consta quién abrió esta cuenta')).toBeVisible()
      await expect(page.getByRole('button', { name: /^Registrar el cobro/ })).toHaveCount(1)
      await expect(page.getByText(/^Sin asentar/)).toHaveCount(2)
      await expect(page.getByText('Anulación sin asentar')).toHaveCount(1)
      await mirar('quien-no-cobra')
      await page.route('**/cuentas-por-cobrar/*/cobros', (r) => r.fulfill({ json: { items: [
        { cobroId: 'k-1', monto: bob('50.00'), formaCobro: 'TRANSFERENCIA', fechaCobro: '2026-12-18T15:10:00Z', estado: 'VIGENTE', asientoContableId: 'a-1' },
        { cobroId: 'k-2', monto: bob('80.00'), formaCobro: 'QR', fechaCobro: '2026-12-17T15:10:00Z', estado: 'ANULACION_PENDIENTE' },
        { cobroId: 'k-3', monto: bob('1250.50'), formaCobro: 'EFECTIVO', fechaCobro: '2026-12-10T13:00:00Z', estado: 'ANULADO', anulacionSinAsentar: true },
      ] } }))
      await page.getByRole('button', { name: 'Cobros de la cuenta de Cliente Sintético 3' }).click()
      const pedir = page.getByRole('button', { name: /Pedir anulación: Cobro de/ })
      await expect(pedir).toHaveCount(1)
      await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/cobros-de-cuenta.${v.nombre}.${tema}.png`, animations: 'disabled' })
      await pedir.click()
      const pedido = page.getByRole('dialog', { name: /Pedir la anulación/ })
      await pedido.getByText('Entró y se devolvió').click()
      await pedido.getByRole('button', { name: 'Pedir anulación' }).click()
      await expect(pedido.getByText('Escribí el número de la devolución.')).toBeVisible()
      await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/anular-cobro.${v.nombre}.${tema}.png`, animations: 'disabled' })
      expect(errores).toEqual([])
    })
  }
}
