import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** CU-114 · liquidación y meses por facturar, en 3 viewports × 2 temas y con sus estados. Red simulada declarada (regla 80.3.10). */
const VIEWPORTS = [{ nombre: 'movil', width: 390, height: 844 }, { nombre: 'tablet', width: 768, height: 1024 }, { nombre: 'escritorio', width: 1440, height: 900 }] as const
const CUENTA = 'e1400000-0000-4000-8000-000000000001'
const fila = (periodo: string, razonSocialFacturacion: string, facturado: string, pendiente: string, liquidado: boolean) => ({ cuentaPublicitariaId: CUENTA, razonSocialFacturacion, periodo, consumo: '200.00', facturado, pendiente, facturadoDeMas: '0.00', moneda: 'BOB', liquidado })
const FILAS = [fila('2026-08', 'Panadería Sintética SRL', '100.00', '100.00', true), fila('2026-10', 'Servicios Generales de Limpieza y Mantenimiento del Altiplano Sintético SA', '0.00', '200.00', false), { ...fila('2026-09', 'Kiosco Sintético', '240.00', '0.00', true), facturadoDeMas: '40.00' }]

async function abrir(page: Page, pendientes: { status: number; json: unknown } | 'nunca', frenada = false): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
  page.on('pageerror', (e) => errores.push(e.message))
  await page.route('**/publicidad/anunciantes?**', (r) => r.fulfill({ json: { items: [{ anuncianteId: CUENTA, tipo: 'SOCIO_COMERCIAL', razonSocialFacturacion: 'Panadería Sintética SRL', estado: 'ACTIVO', creadoEn: '2026-01-01T00:00:00Z', cuentaPublicitariaId: CUENTA, estadoCuenta: 'ACTIVA' }] } }))
  await page.route('**/publicidad/cuentas/*/consumo?**', (r) => r.fulfill({ json: { cuentaPublicitariaId: CUENTA, periodo: '2026-10', total: '200.00', aFacturar: '300.00', liquidado: false, cuentaFrenada: frenada } }))
  await page.route('**/publicidad/liquidaciones-pendientes?**', (r) => (pendientes === 'nunca' ? undefined : r.fulfill(pendientes)))
  await iniciarSesionDePrueba(page, ['PUBLICIDAD_LIQUIDAR', 'PUBLICIDAD_ANUNCIANTES', 'ver:publicidad'])
  await navegarSinRecargar(page, '/publicidad/liquidacion')
  return errores
}

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    const foto = (page: Page, nombre: string) => page.screenshot({ path: `../../.playwright/backoffice/visual/e14/liquidacion-${nombre}.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
    const preparar = async (page: Page) => {
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
    }
    test(`liquidación ${v.nombre} × ${tema} · con datos`, async ({ page }) => {
      await preparar(page)
      const errores = await abrir(page, { status: 200, json: { items: FILAS } })
      await page.getByRole('button', { name: /^Revisar 2026-10/ }).click()
      await expect(page.getByText('Incluye consumo de meses ya liquidados')).toBeVisible()
      await expect(page.getByRole('textbox', { name: 'Período', exact: true })).toHaveValue('2026-10')
      expect(await page.locator('ap-meses-por-facturar .desplazable').evaluate((m) => m.scrollWidth - m.clientWidth), 'la acción no tapa el anunciante ni los importes').toBeLessThanOrEqual(0)
      expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
      await foto(page, 'datos')
      expect(errores).toEqual([])
    })
    test(`liquidación ${v.nombre} × ${tema} · cuenta frenada`, async ({ page }) => {
      await preparar(page)
      const errores = await abrir(page, { status: 200, json: { items: FILAS } }, true)
      await page.getByRole('button', { name: /^Revisar 2026-10/ }).click()
      await expect(page.getByText('Esta cuenta no se puede liquidar')).toBeVisible()
      await expect(page.getByRole('button', { name: 'Liquidar período' })).toHaveCount(0)
      expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
      await foto(page, 'frenada')
      expect(errores).toEqual([])
    })
    test(`liquidación ${v.nombre} × ${tema} · cargando`, async ({ page }) => {
      await preparar(page)
      await abrir(page, 'nunca')
      await expect(page.getByLabel('Cargando los meses por facturar')).toBeVisible()
      await foto(page, 'cargando')
    })
    test(`liquidación ${v.nombre} × ${tema} · error y, al reintentar, vacío`, async ({ page }) => {
      await preparar(page)
      await abrir(page, { status: 500, json: { codigo: 'X', mensaje: 'x', trazaId: 'tz-1' } })
      await expect(page.getByRole('button', { name: 'Volver a intentar' })).toBeVisible()
      await foto(page, 'error')
      await page.unroute('**/publicidad/liquidaciones-pendientes?**')
      await page.route('**/publicidad/liquidaciones-pendientes?**', (r) => r.fulfill({ json: { items: [] } }))
      await page.getByRole('button', { name: 'Volver a intentar' }).click()
      await expect(page.getByText('No queda consumo sin facturar')).toBeVisible()
      await foto(page, 'vacio')
    })
  }
}
