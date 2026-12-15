import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * L13 · CU-58 · visual proof of Configuración → Reportes in 3 viewports × 2 themes: the catalog with data and the run
 * form after a failed run, which now shows the request ID and code instead of a fake «took too long» or an empty result.
 * **Simulated backend, declared**: responses come from `page.route` with SYNTHETIC data shaped like
 * `PaginaDeDefinicionesDeReporte` and `ErrorApi`. It proves layout, states and console, not the service (that is
 * `scripts/verificar_reportes_sql.sh` against PostgreSQL and the `auditoria` tests).
 * Screenshots in `.playwright/backoffice/visual/l13/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const

const DEFINICION = {
  definicionId: 'aaaaaaaa-0000-4000-8000-0000000000d1',
  tipo: 'CONCILIACION_DIARIA',
  nombre: 'Conciliación diaria de custodia',
  descripcion: 'Sintético: saldo de libro contra saldo del banco del día.',
  permisoRequerido: 'AUDITORIA_LEER',
  contieneDatosSensibles: false,
  parametrosEsperados: [{ nombre: 'fecha', tipo: 'FECHA', obligatorio: true }],
}
const CATALOGO = { items: [DEFINICION], proximoDespuesDe: null, proximoDespuesDeId: null }
const FALLO = { codigo: 'AP-INT-01', mensaje: 'relation "x" does not exist', trazaId: 'traza-visual-l13' }

async function preparar(page: Page, viewport: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number]): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/500/.test(m.text())) errores.push(m.text())
  })
  await page.route(/\/reportes\/ejecuciones(\?|$)/, (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ items: [], proximoAntesDe: null, proximoAntesDeId: null }) }))
  await page.route(/\/reportes(\?|$)/, (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(CATALOGO) }))
  await page.route(/\/reportes\/[^/]+\/ejecuciones$/, (r) => r.fulfill({ status: 500, contentType: 'application/json', body: JSON.stringify(FALLO) }))
  await page.setViewportSize({ width: viewport.width, height: viewport.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  await iniciarSesionDePrueba(page, ['ver:configuracion', 'AUDITORIA_LEER'])
  await navegarSinRecargar(page, '/configuracion/reportes')
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  await expect(page.getByText('Conciliación diaria de custodia').first()).toBeVisible()
  return errores
}

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`reportes catálogo — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = await preparar(page, viewport, tema)
      await page.screenshot({ path: `../../.playwright/backoffice/visual/l13/catalogo.${viewport.nombre}.${tema}.png`, fullPage: true })
      expect(errores, 'consola sin errores inesperados').toEqual([])
    })

    test(`reportes ejecución fallida — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = await preparar(page, viewport, tema)
      await page.getByRole('button', { name: /Ejecutar/ }).first().click()
      await page.getByLabel(/fecha/).fill('2026-12-01')
      await page.getByRole('button', { name: 'Ejecutar reporte', exact: true }).click()
      await expect(page.getByText('traza-visual-l13')).toBeVisible()
      await expect(page.getByText(/ID de petición/)).toBeVisible()
      await expect(page.getByText('does not exist')).toHaveCount(0)
      await expect(page.getByLabel(/fecha/)).toHaveValue('2026-12-01')
      await page.screenshot({ path: `../../.playwright/backoffice/visual/l13/ejecucion-fallida.${viewport.nombre}.${tema}.png`, fullPage: true })
      expect(errores, 'consola sin errores inesperados').toEqual([])
    })
  }
}
