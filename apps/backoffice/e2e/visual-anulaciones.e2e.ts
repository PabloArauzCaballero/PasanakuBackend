import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-210 · pedir y confirmar una anulación, en 3 viewports × 2 temas y con sus cuatro estados. Red simulada declarada (regla
 * 65): las reglas las prueban CU210AnularDocumentoTest y CU210ConcurrenciaTest (PostgreSQL). Datos sintéticos.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const id = (n: string) => `e1400000-0000-4000-8000-0000000000${n}`
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const factura = (n: number, estado: string, pagado: string, extra = {}) => ({
  facturaProveedorId: id(`f${n}`), numeroFactura: `F-000${n}`, terceroComercialId: id('b1'), terceroRazonSocial: 'Imprenta Sintética SRL', ordenCompraId: null,
  fechaEmision: '2026-12-01', fechaVencimiento: '2099-01-31', estado, monto: bob('1250.50'), montoPagado: bob(pagado), saldoPendiente: bob(pagado === '0.00' ? '1250.50' : '0.00'),
  aprobadaPorLaSesion: false, asientoContableId: null, ...extra,
})
const FACTURAS = [factura(1, 'APROBADA', '0.00'), factura(2, 'APROBADA', '0.00', { anulacionPendiente: true }), factura(3, 'PAGADA', '1250.50'), factura(4, 'ANULADA', '0.00')]
const PAGOS = [
  { pagoId: id('a1'), monto: bob('1250.50'), formaPago: 'TRANSFERENCIA', numeroComprobante: 'TRF-889120', fechaPago: '2026-12-18T15:10:00Z', estado: 'VIGENTE' },
  { pagoId: id('a2'), monto: bob('1250.50'), formaPago: 'CHEQUE', numeroComprobante: 'CH-00412', fechaPago: '2026-12-10T13:00:00Z', estado: 'ANULADO' },
]
const fila = (n: string, tipo: string, extra = {}) => ({
  anulacionId: id(n), documentoTipo: tipo, documentoId: id(n), numero: 'F-0003', terceroRazonSocial: 'Imprenta Sintética SRL', monto: bob('1250.50'),
  motivo: 'El banco rechazó la transferencia', caso: null, solicitadaEn: '2026-12-20T14:00:00Z', pedidaPorLaSesion: false, ...extra,
})
const COLA = [
  fila('c1', 'PAGO', { caso: 'NUNCA_SALIO' }),
  fila('c2', 'FACTURA', { numero: 'F-0002', motivo: 'Cargada dos veces con otro número', pedidaPorLaSesion: true }),
  fila('c3', 'CUENTA_POR_COBRAR', { numero: null, terceroRazonSocial: null, motivo: 'Cliente equivocado' }),
]

async function abrir(page: Page, cola: { status: number; json: unknown } | 'pendiente' = { status: 200, json: { items: COLA, hayMas: false } }): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
  page.on('pageerror', (e) => errores.push(e.message))
  await page.route('**/erp/ordenes-de-compra?**', (r) => r.fulfill({ json: { items: [] } }))
  await page.route('**/erp/facturas-de-proveedor?**', (r) => r.fulfill({ json: { items: FACTURAS } }))
  await page.route('**/facturas-de-proveedor/*/pagos', (r) => r.fulfill({ json: { items: PAGOS } }))
  await page.route('**/erp/anulaciones-pendientes?**', (r) => (cola === 'pendiente' ? undefined : r.fulfill(cola)))
  // Los permisos juntos no los tiene nadie: acá, solo para ver todas las acciones en una captura.
  await iniciarSesionDePrueba(page, ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_PAGAR'])
  await navegarSinRecargar(page, '/contabilidad/compras')
  return errores
}

const sobra = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
const tapada = (page: Page) => page.locator('.desplazable').evaluate((m) => m.scrollWidth - m.clientWidth)

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`anulaciones ${v.nombre} × ${tema}`, async ({ page }) => {
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      const foto = (nombre: string, fullPage = false) => page.screenshot({ path: `../../.playwright/backoffice/visual/e14/${nombre}.${v.nombre}.${tema}.png`, fullPage, animations: 'disabled' })
      const errores = await abrir(page)
      await page.getByRole('tab', { name: 'Facturas de proveedor' }).click()
      await expect(page.getByText('Alguien pidió anular esta factura')).toBeVisible()
      await expect(page.getByRole('button', { name: 'Pedir anulación: Factura F-0003' })).toHaveCount(0)
      expect(await sobra(page)).toBeLessThanOrEqual(0)
      expect(await tapada(page), 'las acciones no tapan el estado').toBeLessThanOrEqual(0)
      await foto('anular-facturas', true)

      await page.getByRole('button', { name: 'Pagos Factura F-0003' }).click()
      await page.getByRole('button', { name: /Pedir anulación: Pago de/ }).click()
      const pedido = page.getByRole('dialog', { name: /Pedir la anulación/ })
      await expect(pedido.getByText('comprobante todavía no se puede volver a usar')).toBeVisible()
      await pedido.getByText('Salió y volvió').click()
      await pedido.getByRole('button', { name: 'Pedir anulación' }).click()
      await expect(pedido.getByText('Escribí el número de la devolución.')).toBeVisible()
      await foto('anular-pago')
      await pedido.getByRole('button', { name: 'Cancelar' }).click()
      await foto('anular-pagos')
      await page.keyboard.press('Escape')

      await page.getByRole('tab', { name: 'Anulaciones' }).click()
      await expect(page.getByText('La pediste vos')).toBeVisible()
      expect(await sobra(page)).toBeLessThanOrEqual(0)
      expect(await tapada(page), 'las acciones no tapan la fecha').toBeLessThanOrEqual(0)
      await foto('anular-cola', true)
      await page.getByRole('button', { name: /Confirmar la anulación: Pago/ }).click()
      await expect(page.getByRole('dialog')).toContainText('Bs 1.250,50')
      await foto('anular-confirmar')
      expect(errores, 'consola sin errores').toEqual([])
    })
  }
}

for (const [nombre, cola, visible] of [
  ['vacio', { status: 200, json: { items: [], hayMas: false } }, (p: Page) => p.getByText('No hay anulaciones por confirmar').first()],
  ['error', { status: 503, json: { codigo: 'AP-SYS-01', mensaje: 'interno', trazaId: 'tz-1' } }, (p: Page) => p.getByRole('alert').getByRole('button', { name: 'Volver a intentar' })],
  ['cargando', 'pendiente', (p: Page) => p.getByRole('status', { name: 'Cargando anulaciones por confirmar' })],
] as const) {
  test(`anulaciones · ${nombre}`, async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 844 })
    await abrir(page, cola)
    await page.getByRole('tab', { name: 'Anulaciones' }).click()
    await expect(visible(page)).toBeVisible()
    await expect(page.getByText('interno', { exact: true })).toHaveCount(0)
    await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/anular-${nombre}.movil.light.png`, animations: 'disabled' })
  })
}
