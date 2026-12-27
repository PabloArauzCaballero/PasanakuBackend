import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-102 y CU-103 · proveedores y las tres altas, en 3 viewports × 2 temas y con sus estados. Red simulada declarada (regla
 * 80.3.10); el recorrido contra el ERP real está en `e2e-real/erp/altas.real.ts`.
 */
const VIEWPORTS = [{ nombre: 'movil', width: 390, height: 844 }, { nombre: 'tablet', width: 768, height: 1024 }, { nombre: 'escritorio', width: 1440, height: 900 }] as const
const id = (n: number) => `e1400000-0000-4000-8000-00000000000${n}`
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const PROVEEDORES = [
  { terceroId: id(1), razonSocial: 'Imprenta Sintética SRL', documentoFinal: '304', estado: 'ACTIVO', sinAutor: false, creadoEn: '2026-12-20T14:00:00Z' },
  { terceroId: id(2), razonSocial: 'Servicios Generales de Limpieza y Mantenimiento del Altiplano Sintético SA', documentoFinal: null, estado: 'BLOQUEADO', sinAutor: true, creadoEn: '2026-12-10T14:00:00Z' },
]
const orden = (n: number, estado: string, queda: string, p: object = {}) => ({ ordenCompraId: id(n), numero: `OC-000${n}`, terceroComercialId: id(1), terceroRazonSocial: 'Imprenta Sintética SRL', centroCostoId: null, centroCostoNombre: null, estado, monto: bob('1240.50'), creadaEn: '2026-12-20T14:00:00Z', porFacturar: bob(queda), creadaPorLaSesion: false, ...p })
const ORDENES = [orden(1, 'APROBADA', '240.50'), orden(2, 'BORRADOR', '1240.50'), orden(3, 'BORRADOR', '1240.50', { creadaPorLaSesion: true }), orden(4, 'APROBADA', '0.00')]

async function abrir(page: Page, proveedores: { status: number; json: unknown } | 'pendiente' = { status: 200, json: { items: PROVEEDORES } }): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
  page.on('pageerror', (e) => errores.push(e.message))
  await page.route('**/erp/ordenes-de-compra?**', (r) => r.fulfill({ json: { items: ORDENES } }))
  await page.route('**/erp/proveedores?**', (r) => (proveedores === 'pendiente' ? undefined : r.fulfill(proveedores)))
  await page.route('**/erp/opciones-de-gasto', (r) => r.fulfill({ json: { centros: [{ id: id(7), codigo: 'CC-COMERCIAL', nombre: 'Comercial y publicidad' }], cuentas: [{ id: id(8), codigo: '5.3.02', nombre: 'Gastos generales y servicios de terceros' }], cuentasDisponibles: true } }))
  await iniciarSesionDePrueba(page, ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'])
  await navegarSinRecargar(page, '/contabilidad/compras')
  return errores
}
const sobra = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
const tapada = (page: Page) => page.locator('.desplazable').evaluate((m) => m.scrollWidth - m.clientWidth)

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`altas ${v.nombre} × ${tema}`, async ({ page }) => {
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      const foto = (nombre: string, fullPage = false) => page.screenshot({ path: `../../.playwright/backoffice/visual/e14/altas-${nombre}.${v.nombre}.${tema}.png`, fullPage, animations: 'disabled' })
      const errores = await abrir(page)
      await expect(page.getByText('La creaste vos')).toBeVisible()
      expect(await sobra(page)).toBeLessThanOrEqual(0)
      expect(await tapada(page), 'las acciones no tapan el monto ni el estado').toBeLessThanOrEqual(0)
      await foto('ordenes', true)

      await page.getByRole('button', { name: 'Nueva orden de compra' }).click()
      await page.getByRole('button', { name: 'Crear la orden' }).click()
      await expect(page.getByText('Elegí a quién se le compra.')).toBeVisible()
      await foto('nueva-orden')
      await page.getByRole('button', { name: 'Cancelar' }).click()

      await page.getByRole('button', { name: 'Cargar una factura de la orden OC-0001' }).click()
      await page.getByLabel('Monto de la factura').fill('240,51')
      await page.getByLabel('Centro de costo (opcional)').selectOption(id(7))
      await page.getByLabel('Cuenta de gasto (opcional)').selectOption(id(8))
      await page.getByRole('button', { name: 'Cargar la factura' }).click()
      await expect(page.getByText('Supera lo que queda por facturar')).toBeVisible()
      await foto('nueva-factura')
      // Lo escrito queda en la memoria de la pestaña: se cierra sin preguntar y al volver sigue.
      await expect(page.getByText('Si cerrás este formulario')).toBeVisible()
      await page.getByRole('button', { name: 'Cancelar' }).click()
      await expect(page.getByLabel('Monto de la factura')).toHaveCount(0)
      await page.getByRole('button', { name: 'Cargar una factura de la orden OC-0001' }).click()
      await expect(page.getByText('Recuperamos lo que habías escrito')).toBeVisible()
      await expect(page.getByLabel('Monto de la factura')).toHaveValue('240,51')
      await expect(page.getByLabel('Cuenta de gasto (opcional)')).toHaveValue(id(8))
      await foto('factura-recuperada')
      await page.getByRole('button', { name: 'Empezar de cero' }).click()
      await expect(page.getByLabel('Monto de la factura')).toHaveValue('')
      await page.getByRole('button', { name: 'Cancelar' }).click()

      await page.getByRole('tab', { name: 'Proveedores' }).click()
      await expect(page.getByText('Por reconfirmar').last()).toBeVisible()
      expect(await sobra(page)).toBeLessThanOrEqual(0)
      await foto('proveedores', true)
      await page.getByRole('button', { name: 'Nuevo proveedor' }).click()
      await page.getByRole('button', { name: 'Dar de alta' }).click()
      await foto('nuevo-proveedor')
      expect(errores, 'consola sin errores').toEqual([])
    })
  }
}

test('factura · nada de lo escrito queda guardado en el navegador', async ({ page }) => {
  const cargar = page.getByRole('button', { name: 'Cargar una factura de la orden OC-0001' })
  await abrir(page)
  await cargar.click()
  await page.getByLabel('Número de la factura').fill('F-77')
  await expect(page.getByText('Si cerrás este formulario')).toBeVisible()
  const guardado = await page.evaluate(async () => JSON.stringify([{ ...localStorage }, { ...sessionStorage }, (await indexedDB.databases()).map((b) => b.name)]))
  expect(guardado).not.toContain('F-77')
  expect(guardado).not.toContain('borradores')
  await page.unrouteAll({ behavior: 'ignoreErrors' })
  await page.reload()
  await abrir(page)
  await cargar.click()
  await expect(page.getByLabel('Número de la factura')).toHaveValue('')
})

for (const [nombre, proveedores, visible] of [
  ['vacio', { status: 200, json: { items: [] } }, (p: Page) => p.getByText('No hay proveedores').first()],
  ['error', { status: 503, json: { mensaje: 'interno' } }, (p: Page) => p.getByRole('alert').getByRole('button', { name: 'Volver a intentar' })],
  ['cargando', 'pendiente', (p: Page) => p.getByRole('status', { name: 'Cargando proveedores' })],
] as const) {
  test(`proveedores · ${nombre}`, async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 844 })
    await abrir(page, proveedores)
    await page.getByRole('tab', { name: 'Proveedores' }).click()
    await expect(visible(page)).toBeVisible()
    await expect(page.getByText('interno', { exact: true })).toHaveCount(0)
    await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/altas-${nombre}.movil.light.png`, animations: 'disabled' })
  })
}
