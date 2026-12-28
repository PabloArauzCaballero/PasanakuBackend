import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** CU-210 · corregir un pago cargado con un dato equivocado (R-CTB-57), 3 viewports × 2 temas. Red simulada declarada (regla 80.3.10). */
const VIEWPORTS = [{ nombre: 'movil', width: 390, height: 844 }, { nombre: 'tablet', width: 768, height: 1024 }, { nombre: 'escritorio', width: 1440, height: 900 }] as const
const id = (n: string) => `e1400000-0000-4000-8000-0000000000${n}`
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const factura = (n: number, extra: object) => ({
  facturaProveedorId: id(`f${n}`), numeroFactura: `F-000${n}`, terceroComercialId: id('b1'), terceroRazonSocial: 'Imprenta Sintética SRL', ordenCompraId: null, fechaEmision: '2026-12-01', fechaVencimiento: '2099-01-31',
  estado: 'APROBADA', monto: bob('1250.50'), montoPagado: bob('0.00'), saldoPendiente: bob('1250.50'), aprobadaPorLaSesion: false, asientoContableId: id('d1'), ...extra,
})
const pago = (n: string, extra: object) => ({ pagoId: id(n), monto: bob('1250.50'), formaPago: 'TRANSFERENCIA', numeroComprobante: 'TRF-889120', fechaPago: '2026-12-18T15:10:00Z', estado: 'VIGENTE', asientoContableId: id('d2'), ...extra })
const PAGOS: Record<string, object[]> = {
  [id('f1')]: [pago('a1', { monto: bob('125.05'), estado: 'ANULADO', porReemplazar: true })],
  [id('f2')]: [pago('a2', { reemplazaA: id('a3'), registradoPorLaSesion: true }), pago('a3', { monto: bob('125.05'), estado: 'ANULADO', fechaPago: '2026-12-10T13:00:00Z' })],
}

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`dato equivocado ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
      page.on('pageerror', (e) => errores.push(e.message))
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      await page.route('**/erp/ordenes-de-compra?**', (r) => r.fulfill({ json: { items: [] } }))
      await page.route('**/erp/facturas-de-proveedor?**', (r) => r.fulfill({ json: { items: [factura(1, { pagoPorReemplazar: true }), factura(2, { estado: 'PAGADA', montoPagado: bob('1250.50'), saldoPendiente: bob('0.00') })] } }))
      await page.route('**/facturas-de-proveedor/*/pagos', (r) => r.fulfill({ json: { items: PAGOS[r.request().url().split('/').at(-2)!] } }))
      await page.route('**/erp/anulaciones-pendientes?**', (r) => r.fulfill({ json: { hayMas: false, items: [{ anulacionId: id('c1'), documentoTipo: 'PAGO', documentoId: id('a9'), numero: 'F-0007', terceroRazonSocial: 'Imprenta Sintética SRL', monto: bob('125.05'), motivo: 'El importe se copió mal', caso: 'DATO_EQUIVOCADO', sinOtraPersona: true, solicitadaEn: '2026-12-20T14:00:00Z', pedidaPorLaSesion: false }] } }))
      const foto = async (nombre: string, fullPage = false) => {
        expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), 'la página no se desborda').toBeLessThanOrEqual(0)
        await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/dato-${nombre}.${v.nombre}.${tema}.png`, fullPage, animations: 'disabled' })
      }
      // Los permisos juntos no los tiene nadie: acá, solo para ver todas las acciones en una captura.
      await iniciarSesionDePrueba(page, ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_PAGAR'])
      await navegarSinRecargar(page, '/contabilidad/compras')
      await page.getByRole('tab', { name: 'Facturas de proveedor' }).click()
      await expect(page.getByText('Falta volver a cargar un pago')).toBeVisible()
      await expect(page.getByRole('button', { name: 'Pedir anulación: Factura F-0001' })).toHaveCount(0)
      await foto('facturas', true)

      await page.getByRole('button', { name: 'Pagos Factura F-0001' }).click()
      await expect(page.getByText('Se cargó con un dato equivocado')).toBeVisible()
      await foto('por-cargar')
      await page.keyboard.press('Escape')

      await page.getByRole('button', { name: 'Pagos Factura F-0002' }).click()
      await expect(page.getByText('Corrige al pago anulado')).toBeVisible()
      await foto('corregido')
      await page.getByRole('button', { name: /Pedir anulación: Pago de/ }).click()
      const pedido = page.getByRole('dialog', { name: /Pedir la anulación/ })
      await pedido.getByText('Salió, pero se cargó con un dato equivocado').click()
      await pedido.getByRole('button', { name: 'Pedir anulación' }).click()
      await expect(pedido.getByText('Lo pide otra persona.')).toBeVisible()
      await foto('pedido')
      await pedido.getByRole('button', { name: 'Cancelar' }).click()
      await expect(pedido).toHaveCount(0)
      await expect(page.getByRole('button', { name: /Pedir anulación: Pago de/ })).toBeFocused()
      await page.keyboard.press('Escape')

      await page.getByRole('tab', { name: 'Anulaciones' }).click()
      await expect(page.getByText('dejó dicho que no hay otra persona')).toBeVisible()
      await foto('cola', true)

      await page.getByRole('tab', { name: 'Facturas de proveedor' }).click()
      await page.getByRole('button', { name: 'Registrar el pago de la factura F-0001' }).click()
      await expect(page.getByText('no lo transfieras de nuevo')).toBeVisible()
      await foto('pagar')
      expect(errores, 'consola sin errores').toEqual([])
    })
  }
}
