import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-06 · prueba visual de los plazos de Cumplimiento en 3 viewports × 2 temas y sus estados.
 * **Backend simulado, declarado**: `page.route` responde datos SINTÉTICOS con la forma de cumplimiento.yaml 3.5.0. Prueba
 * diseño, estados y consola; no el servicio. Capturas en `.playwright/backoffice/visual/plazos/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const dia = (n: number) => new Date(Date.now() + n * 86_400_000).toISOString().slice(0, 10)
const plazo = (n: number, tipo: string, referencia: string | null, venceEl: string | null, situacion: string) => ({ tipo, referenciaId: `06000000-0000-4000-8000-${String(n).padStart(12, '0')}`, referencia, venceEl, situacion })
const pagina = (items: object[], vencidos: number, porVencer: number, sinPlazo: number) => ({ items, vencidos, porVencer, sinPlazo, proximoDespuesDe: null, proximoDespuesDeId: null })
const DATOS = pagina([
  plazo(1, 'REVISION_CONOCIMIENTO', null, dia(-12), 'VENCIDO'),
  plazo(2, 'RECLAMO', 'REC-2026-0041', dia(-2), 'VENCIDO'),
  plazo(3, 'OFICIO', 'ASFI', dia(1), 'POR_VENCER'),
  plazo(4, 'REPORTE', 'PCC-01 2026-12', dia(4), 'POR_VENCER'),
  plazo(5, 'CONTINUIDAD', 'Acreditación de cargas', dia(20), 'POR_VENCER'),
  plazo(6, 'ALERTA_SIN_ANALISTA', 'ALTA', null, 'SIN_PLAZO'),
], 2, 3, 1)
const ESTADOS = [
  { nombre: 'datos', lista: [200, DATOS], espera: /2 vencidos y 3 por vencer/ },
  { nombre: 'vacio', lista: [200, pagina([], 0, 0, 0)], espera: /No hay nada vencido/ },
  { nombre: 'error', lista: [500, { codigo: 'AP-INT-01', mensaje: 'x', trazaId: 'traza-visual' }], espera: /Volver a intentar/ },
  { nombre: 'cargando', lista: null, espera: /en un solo lugar/ },
] as const

async function responder(page: Page, ruta: RegExp, respuesta: readonly [number, unknown] | null): Promise<void> {
  await page.route(ruta, async (r) => {
    if (respuesta) await r.fulfill({ status: respuesta[0], contentType: 'application/json', body: JSON.stringify(respuesta[1]) })
  })
}

for (const estado of ESTADOS) {
  for (const viewport of VIEWPORTS) {
    for (const tema of ['light', 'dark'] as const) {
      test(`plazos ${estado.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !/500/.test(m.text())) errores.push(m.text())
        })
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema })
        await responder(page, /\/uif\/plazos(\?|$)/, estado.lista)
        await iniciarSesionDePrueba(page, ['CUMPLIMIENTO_REPORTAR', 'CUMPLIMIENTO_ALERTAS', 'RECLAMO_VER'])
        await navegarSinRecargar(page, '/cumplimiento/plazos')
        await expect(page.getByRole('heading', { level: 1, name: /Plazos de Cumplimiento/ })).toBeVisible()
        await expect(page.getByText(estado.espera).first()).toBeVisible()
        await page.screenshot({ path: `../../.playwright/backoffice/visual/plazos/${estado.nombre}.${viewport.nombre}.${tema}.png`, fullPage: true })
        const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
        expect(desborde, 'la página no se desplaza a lo ancho').toBeLessThanOrEqual(0)
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
  }
}
