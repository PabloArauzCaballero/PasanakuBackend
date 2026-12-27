import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-103 · cargar, aprobar y pagar son de tres personas: lista, aprobación y pago, en 3 viewports × 2 temas, con sus cuatro
 * estados. Red simulada declarada (regla 65): el contrato es erp 1.1.0; la persistencia y los controles los prueban
 * CU103AprobacionYComprobanteTest (PostgreSQL) y PagoDeFacturaWebTest (HTTP). Datos sintéticos.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const CAPTURAS = '../../.playwright/backoffice/visual/e14'
const LISTA = '**/erp/facturas-de-proveedor?**'
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const factura = (n: number, estado: string, extra: Record<string, unknown> = {}) => ({
  facturaProveedorId: `e1400000-0000-4000-8000-00000000000${n}`, numeroFactura: `F-000${n}`, terceroComercialId: 'e1400000-0000-4000-8000-0000000000b1',
  terceroRazonSocial: 'Imprenta Sintética SRL', ordenCompraId: null, fechaEmision: '2026-12-01', fechaVencimiento: '2099-01-31', estado,
  monto: bob('1250.50'), montoPagado: bob('0.00'), saldoPendiente: bob('1250.50'), aprobadaPorLaSesion: false, cargadaPorLaSesion: false, pedidaPorLaSesion: false, asientoContableId: null, ...extra,
})
const FACTURAS = [
  factura(1, 'REGISTRADA'),
  factura(2, 'REGISTRADA', { cargadaPorLaSesion: true }),
  factura(3, 'REGISTRADA', { pedidaPorLaSesion: true }),
  factura(4, 'APROBADA'),
  factura(5, 'APROBADA', { aprobadaPorLaSesion: true }),
  factura(6, 'PAGADA', { montoPagado: bob('1250.50'), saldoPendiente: bob('0.00') }),
]

async function abrir(page: Page, respuesta: { status: number; json: unknown } | 'pendiente' = { status: 200, json: { items: FACTURAS } }): Promise<void> {
  await page.route('**/erp/ordenes-de-compra?**', (route) => route.fulfill({ status: 200, json: { items: [] } }))
  await page.route(LISTA, (route) => (respuesta === 'pendiente' ? undefined : route.fulfill(respuesta)))
  // Los dos permisos juntos no los tiene nadie (par incompatible): acá, solo para ver las dos acciones en una captura.
  await iniciarSesionDePrueba(page, ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_PAGAR'])
  await navegarSinRecargar(page, '/contabilidad/compras')
  await page.getByRole('tab', { name: 'Facturas de proveedor' }).click()
}

const desborde = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
/** Lo que la tabla sobra de su marco: si sobra, la columna fija de acciones cubre el saldo o el estado. */
const tapada = (page: Page) => page.locator('.desplazable').evaluate((m) => m.scrollWidth - m.clientWidth)

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`compras — lista, aprobar y pagar ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
      page.on('pageerror', (e) => errores.push(e.message))
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema })
      const foto = (nombre: string, fullPage = false) => page.screenshot({ path: `${CAPTURAS}/${nombre}.${viewport.nombre}.${tema}.png`, fullPage, animations: 'disabled' })
      await abrir(page)
      await expect(page.getByText('Quien pidió la compra no aprueba su factura')).toBeVisible()
      await expect(page.getByRole('button', { name: 'Aprobar la factura F-0001' })).toBeVisible()
      await expect(page.getByRole('button', { name: 'Aprobar la factura F-0002' })).toHaveCount(0)
      await expect(page.getByText('31 ene 2099').first()).toBeVisible()
      expect(await desborde(page), 'sin desborde horizontal').toBeLessThanOrEqual(0)
      expect(await tapada(page), 'la columna de acciones no tapa el estado').toBeLessThanOrEqual(0)
      await foto('lista', true)

      await page.route('**/aprobacion', (route) => route.fulfill({ status: 422, json: { codigo: 'AP-CU103-08', mensaje: 'interno', trazaId: 'tz-1' } }))
      await page.getByRole('button', { name: 'Aprobar la factura F-0001' }).click()
      await expect(page.getByRole('dialog')).toContainText('Imprenta Sintética SRL')
      await foto('aprobar')
      await page.getByRole('dialog').getByRole('button', { name: 'Cancelar' }).click()

      await page.getByRole('button', { name: 'Registrar el pago de la factura F-0004' }).click()
      const ficha = page.getByRole('dialog')
      await expect(ficha.getByText('Efectivo')).toHaveCount(0)
      await ficha.getByLabel('Monto a pagar').fill('1250,50')
      await ficha.getByRole('button', { name: /Registrar el pago/ }).click()
      await expect(ficha.getByText('Escribí el número: sin él, el pago no se registra.')).toBeVisible()
      await foto('pagar')
      expect(errores, 'consola sin errores').toEqual([])
    })
  }
}

for (const tema of TEMAS) {
  test(`compras — cargando, vacío y error × ${tema}`, async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 844 })
    await page.emulateMedia({ colorScheme: tema })
    for (const [estado, respuesta] of [['vacio', { status: 200, json: { items: [] } }], ['error', { status: 500, json: { mensaje: 'interno', trazaId: 'tz-9' } }], ['cargando', 'pendiente']] as const) {
      await page.unrouteAll()
      await abrir(page, respuesta)
      if (estado === 'vacio') await expect(page.getByText('No hay facturas', { exact: false }).first()).toBeVisible()
      if (estado === 'error') await expect(page.getByRole('alert').first()).toBeVisible()
      await expect(page.getByText('interno', { exact: true })).toHaveCount(0)
      await page.screenshot({ path: `${CAPTURAS}/${estado}.movil.${tema}.png`, fullPage: true, animations: 'disabled' })
    }
  })
}

const SIN_AUTOR = [
  { documentoTipo: 'FACTURA', documentoId: 'e1400000-0000-4000-8000-0000000000d1', referencia: 'F-0123', terceroRazonSocial: 'Imprenta Sintética SRL' },
  { documentoTipo: 'ORDEN', documentoId: 'e1400000-0000-4000-8000-0000000000d2', referencia: 'OC-0045', terceroRazonSocial: 'Imprenta Sintética SRL' },
  { documentoTipo: 'PROVEEDOR', documentoId: 'e1400000-0000-4000-8000-0000000000d3', referencia: null, terceroRazonSocial: 'Limpieza Sintética del Sur SRL' },
]

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`compras — por reconfirmar ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema })
      await page.route('**/erp/documentos-sin-autor?**', (route) => route.fulfill({ status: 200, json: { items: SIN_AUTOR, hayMas: false } }))
      await abrir(page)
      await page.getByRole('tab', { name: 'Por reconfirmar' }).click()
      await expect(page.getByText('Limpieza Sintética del Sur SRL')).toBeVisible()
      expect(await desborde(page), 'sin desborde horizontal').toBeLessThanOrEqual(0)
      expect(await tapada(page), 'la columna de acciones no tapa nada').toBeLessThanOrEqual(0)
      await page.screenshot({ path: `${CAPTURAS}/reconfirmar.${viewport.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      await page.getByRole('button', { name: 'Reconfirmar: Factura F-0123' }).click()
      await page.getByRole('dialog').getByRole('button', { name: 'Reconfirmar' }).click()
      await expect(page.getByRole('dialog').getByText('Escribí qué revisaste')).toBeVisible()
      await page.screenshot({ path: `${CAPTURAS}/reconfirmar-dialogo.${viewport.nombre}.${tema}.png`, animations: 'disabled' })
      expect(errores, 'consola sin errores').toEqual([])
    })
  }
}
