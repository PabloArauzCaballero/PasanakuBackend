import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** Condición 279 · quien solo paga: qué estados puede filtrar y qué se le dice si manda un pago sin importe. Red simulada (regla 80.3.10). */
const BS = (monto: string) => ({ monto, moneda: 'BOB' })
const FACTURA = {
  facturaProveedorId: 'e1400000-0000-4000-8000-000000000101', numeroFactura: 'FAC-2026-0001', terceroComercialId: 'e1400000-0000-4000-8000-000000000201', terceroRazonSocial: 'Imprenta Sintética SRL', ordenCompraId: null,
  fechaEmision: '2026-12-01', fechaVencimiento: '2099-01-20', estado: 'APROBADA', monto: BS('1240.50'), montoPagado: BS('0.00'), saldoPendiente: BS('1240.50'), aprobadaPorLaSesion: false, asientoContableId: null, pagoHabilitado: true,
}

for (const [nombre, width, height] of [['movil', 360, 800], ['tablet', 768, 1024], ['escritorio', 1440, 900]] as const) {
  for (const tema of ['light', 'dark'] as const) {
    test(`Tesorería · pago sin importe — ${nombre} × ${tema}`, async ({ page }) => {
      let pagos = 0
      await page.setViewportSize({ width, height })
      await page.emulateMedia({ colorScheme: tema })
      await page.route('**/erp/facturas-de-proveedor?**', (r) => r.fulfill({ json: { items: [FACTURA] } }))
      await page.route('**/erp/facturas-de-proveedor/*/pagos', (r) => { pagos++; return r.fulfill({ status: 500, json: {} }) })
      await iniciarSesionDePrueba(page, ['TESORERIA', 'CONTABILIDAD_ERP_PAGAR'])
      await navegarSinRecargar(page, '/contabilidad/compras')
      await expect(page.getByLabel('Estado de la factura').locator('option')).toHaveText(['Todos', 'Aprobada', 'Pagada en parte', 'Pagada'])
      await page.getByRole('button', { name: /Registrar el pago/ }).click()
      const pago = page.getByRole('dialog')
      await pago.getByLabel('Monto a pagar').fill('0')
      await pago.getByRole('button', { name: /Registrar el pago/ }).click()
      await expect(pago.getByText('Escribí un monto mayor que cero')).toBeVisible()
      await expect(pago.getByLabel('Monto a pagar')).toHaveAttribute('aria-invalid', 'true')
      expect(pagos).toBe(0)
      expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
      await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/279/${nombre}.${tema}.png`, animations: 'disabled' })
    })
  }
}
