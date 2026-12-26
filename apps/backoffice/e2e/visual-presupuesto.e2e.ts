import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** CU-101 · presupuestos, en 3 viewports × 2 temas y con sus cuatro estados. Red simulada declarada (regla 80.3.10). */
const VIEWPORTS = [{ nombre: 'movil', width: 390, height: 844 }, { nombre: 'tablet', width: 768, height: 1024 }, { nombre: 'escritorio', width: 1440, height: 900 }] as const
const id = (n: number) => `e1400000-0000-4000-8000-00000000000${n}`
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const partida = (n: number, centro: string, estado: string, presupuestado: string, ejecutado: string) => ({
  partidaId: id(n), presupuestoId: id(9), presupuestoNombre: 'Gastos del ejercicio 2026', estado, centroCostoId: id(n), centroCostoNombre: centro, cuentaContableId: id(8), periodoContableId: id(7),
  anio: 2026, mes: 10, fechaInicioPeriodo: '2026-10-01', montoPresupuestado: bob(presupuestado), montoEjecutado: bob(ejecutado),
})
const PARTIDAS = [
  partida(1, 'Tecnología', 'APROBADO', '1000.00', '1000.01'),
  partida(2, 'Comercial, publicidad y relaciones institucionales del Altiplano y los Valles', 'APROBADO', '125000.00', '98450.75'),
  partida(3, 'Administración', 'APROBADO', '500.00', '500.00'),
  partida(4, 'Operaciones', 'BORRADOR', '20000.00', '0.00'),
]

async function abrir(page: Page, respuesta: { status: number; json: unknown } | 'nunca'): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
  page.on('pageerror', (e) => errores.push(e.message))
  await page.route('**/erp/partidas-presupuestarias?**', (r) => (respuesta === 'nunca' ? undefined : r.fulfill(respuesta)))
  await iniciarSesionDePrueba(page, ['CONTABILIDAD_ERP_PRESUPUESTO'])
  await navegarSinRecargar(page, '/contabilidad/presupuesto')
  return errores
}
const sobra = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    const foto = async (page: Page, nombre: string) => {
      expect(await sobra(page), 'la página no se desborda').toBeLessThanOrEqual(0)
      await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/presupuesto-${nombre}.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
    }
    const preparar = async (page: Page) => {
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
    }
    test(`presupuesto ${v.nombre} × ${tema} · una partida pasada por un centavo se marca, la justa no`, async ({ page }) => {
      await preparar(page)
      const errores = await abrir(page, { status: 200, json: { items: PARTIDAS } })
      await expect(page.locator('.desplazable').getByText('relaciones institucionales')).toBeVisible()
      await expect(page.locator('.desviacion.sobre')).toHaveCount(1)
      await expect(page.locator('.desviacion.sobre')).toContainText('0,01')
      // El último dato de cada fila se ve sin desplazar la tabla, en los tres anchos.
      const marco = page.locator('.desplazable')
      expect(await marco.evaluate((m) => m.scrollWidth - m.clientWidth), 'los importes entran en la tabla').toBeLessThanOrEqual(0)
      await expect(marco.getByText('Gastos del ejercicio 2026 · octubre 2026')).toHaveCount(PARTIDAS.length)
      await foto(page, 'datos')
      const ultima = marco.getByText('Borrador', { exact: true })
      await ultima.scrollIntoViewIfNeeded()
      await expect(ultima).toBeInViewport({ ratio: 1 })
      expect(errores, 'consola sin errores').toEqual([])
    })
    test(`presupuesto ${v.nombre} × ${tema} · cargando`, async ({ page }) => {
      await preparar(page)
      await abrir(page, 'nunca')
      await expect(page.getByRole('status', { name: /^Cargando/ })).toBeVisible()
      await expect(page.getByText('Partidas en la página')).toHaveCount(0)
      await foto(page, 'cargando')
    })
    test(`presupuesto ${v.nombre} × ${tema} · error y, al reintentar, vacío`, async ({ page }) => {
      await preparar(page)
      await abrir(page, { status: 503, json: { mensaje: 'interno' } })
      const reintentar = page.getByRole('button', { name: 'Volver a intentar' })
      await expect(reintentar).toBeVisible()
      await expect(page.getByText('interno', { exact: true })).toHaveCount(0)
      await foto(page, 'error')
      await page.unroute('**/erp/partidas-presupuestarias?**')
      await page.route('**/erp/partidas-presupuestarias?**', (r) => r.fulfill({ json: { items: [] } }))
      await reintentar.click()
      await expect(page.getByText('Las partidas aparecen cuando el Directorio aprueba')).toBeVisible()
      await foto(page, 'vacio')
    })
  }
}
