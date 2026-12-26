import { expect, test } from '@playwright/test'
import { permisosDeCargo } from './apoyo/cargos'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** CU-106 · los estados financieros generados, con el cargo de Contabilidad, que también los genera, en 3 viewports × 2 temas y sus estados. Red simulada declarada (regla 80.3.10). */
const VIEWPORTS = [{ nombre: 'movil', width: 390, height: 844 }, { nombre: 'tablet', width: 768, height: 1024 }, { nombre: 'escritorio', width: 1440, height: 900 }] as const
const PERIODO = '2f1c0000-0000-4000-8000-000000000001'
const estado = (n: number, extra: object = {}) => ({ estadoFinancieroId: `ef-${n}`, tipo: n % 2 ? 'BALANCE_GENERAL' : 'ESTADO_RESULTADOS', anio: 2026, mes: 12 - n, generadoEn: '2026-12-02T14:00:00Z', hashContenido: `${n}a1b2c3d`.repeat(8), provisorio: false, ...extra })

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`estados generados ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      let responder: 'datos' | 'vacio' | 'nunca' | 'error' = 'datos'
      await page.route('**/erp/estados-financieros?**', (r) => {
        if (responder === 'nunca') return
        if (responder === 'error') return r.fulfill({ status: 500, json: {} })
        return r.fulfill({ json: { items: responder === 'vacio' ? [] : [estado(1, { provisorio: true }), estado(2), estado(3)] } })
      })
      await iniciarSesionDePrueba(page, permisosDeCargo('CONTABILIDAD'))
      const mirar = async (nombre: string) => {
        // Con `poll`: la entrada de la pantalla se desplaza unos píxeles mientras dura.
        await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
        await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/estados-${nombre}.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      }
      const titulo = page.getByRole('heading', { name: 'Estados financieros generados', level: 1 })
      const abrir = async (que: typeof responder) => {
        responder = que
        await navegarSinRecargar(page, '/ayuda')
        await expect(titulo).toHaveCount(0)
        await navegarSinRecargar(page, '/contabilidad/estados')
        await expect(titulo).toBeVisible()
      }
      await abrir('datos')
      await expect(page.getByRole('button', { name: 'Descargar Balance general de noviembre 2026' })).toBeVisible()
      await expect(page.getByRole('button', { name: /Generar/ })).toHaveCount(0)
      expect(await page.locator('.desplazable').evaluate((m) => m.scrollWidth - m.clientWidth), 'las acciones no tapan columnas').toBeLessThanOrEqual(0)
      await mirar('datos')
      await page.route('**/erp/periodos/vigente', (r) => r.fulfill({ json: { periodoId: PERIODO, anio: 2026, mes: 12, estado: 'ABIERTO', fechaInicio: '2026-12-01', fechaFin: '2026-12-31' } }))
      await page.route('**/erp/periodos/*/estados-financieros', (r) => r.fulfill({ status: 201, json: { ...estado(1, { provisorio: true }), cuadra: true } }))
      await navegarSinRecargar(page, `/contabilidad/estados/${PERIODO}`)
      await page.getByRole('button', { name: 'Generar el estado financiero' }).first().click()
      await expect(page.locator('ap-seccion-de-expediente').getByText('Provisorio', { exact: true })).toBeVisible()
      await mirar('generado')
      await abrir('vacio')
      await expect(page.getByText('Todavía no se generó ninguno')).toBeVisible()
      await mirar('vacio')
      await abrir('nunca')
      await mirar('cargando')
      expect(errores).toEqual([])
      await abrir('error')
      await expect(page.getByRole('button', { name: 'Volver a intentar' })).toBeVisible()
      await mirar('error')
    })
  }
}

test('Auditoría lee los estados generados y no puede generar uno: el servidor pide CONTABILIDAD_ERP_ESTADOS_GENERAR', async ({ page }) => {
  await page.route('**/erp/estados-financieros?**', (r) => r.fulfill({ json: { items: [estado(1)] } }))
  await iniciarSesionDePrueba(page, permisosDeCargo('AUDITOR_INTERNO'))
  await navegarSinRecargar(page, '/contabilidad/estados')
  await expect(page.getByRole('button', { name: /^Descargar Balance general/ })).toBeVisible()
  await navegarSinRecargar(page, `/contabilidad/estados/${PERIODO}`)
  await expect(page).toHaveURL(/\/tablero$/)
})
