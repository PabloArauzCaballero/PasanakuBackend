import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-06 · prueba visual de los plazos de Cumplimiento en 3 viewports × 2 temas y sus estados.
 * **Backend simulado, declarado**: `page.route` responde datos SINTÉTICOS con la forma de cumplimiento.yaml 3.6.0. Prueba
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

const REVISION = { calificacionId: '06000000-0000-4000-8000-000000000001', usuarioId: '06000000-0000-4000-8000-0000000000a1', nivelDeRiesgo: 'ALTO', cadaCuantosMeses: 6, venceEl: dia(-12), anteriorEl: dia(-195), anteriorResultado: 'RATIFICADA' }
const DIALOGOS = [
  { nombre: 'revision', revision: [200, REVISION], espera: /Qué miraste/ },
  { nombre: 'revision-errores', revision: [200, REVISION], espera: /Qué miraste/ },
  { nombre: 'revision-no-carga', revision: [500, { codigo: 'AP-INT-01', mensaje: 'x', trazaId: 'traza-visual' }], espera: /No se pudo abrir/ },
  { nombre: 'revision-hecha', revision: [200, REVISION], espera: /Qué miraste/ },
] as const

for (const caso of DIALOGOS) {
  for (const viewport of VIEWPORTS) {
    for (const tema of ['light', 'dark'] as const) {
      test(`plazos ${caso.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !/500/.test(m.text())) errores.push(m.text())
        })
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema })
        await responder(page, /\/uif\/plazos(\?|$)/, [200, DATOS])
        await page.route(/\/uif\/revisiones-de-conocimiento\//, async (r) => {
          const [status, cuerpo] = r.request().method() === 'POST' ? [201, { revisionId: 'r-1', resultado: 'OBSERVADA', registradaEl: dia(0), proximaEl: dia(182) }] : caso.revision
          await r.fulfill({ status: status as number, contentType: 'application/json', body: JSON.stringify(cuerpo) })
        })
        await iniciarSesionDePrueba(page, ['CUMPLIMIENTO_REPORTAR', 'PARTICIPANTES_LEER'])
        await navegarSinRecargar(page, '/cumplimiento/plazos')
        await page.getByRole('button', { name: 'Registrar la revisión' }).first().click()
        const dialogo = page.getByRole('dialog', { name: /Registrar una revisión/ })
        await expect(dialogo.getByText(caso.espera).first()).toBeVisible()
        const confirmar = dialogo.getByRole('button', { name: 'Registrar la revisión' })
        if (caso.nombre === 'revision-errores') {
          await confirmar.click()
          await expect(dialogo.getByText(/Elegí cómo terminó/)).toBeVisible()
        }
        if (caso.nombre === 'revision-hecha') {
          await dialogo.getByText('Hace falta algo más').click()
          await dialogo.getByLabel('Qué miraste').fill('Datos, ocupación y movimientos del período. Cambió la ocupación.')
          await dialogo.getByLabel('Dónde queda la documentación').fill('EXP-2026-0001')
          await confirmar.click()
          await expect(page.getByText(/Revisión registrada/)).toBeVisible()
          await expect(dialogo).toBeHidden()
        }
        await page.screenshot({ path: `../../.playwright/backoffice/visual/plazos/${caso.nombre}.${viewport.nombre}.${tema}.png`, fullPage: caso.nombre === 'revision-hecha' })
        const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
        expect(desborde, 'la página no se desplaza a lo ancho').toBeLessThanOrEqual(0)
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
  }
}

// CU-56 · el plan que se probó se elige por el nombre de su proceso.
for (const viewport of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`continuidad, elegir el plan — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema })
      await responder(page, /\/continuidad\/pruebas(\?|$)/, [200, { items: [], proximoAntesDe: null, proximoAntesDeId: null }])
      await responder(page, /\/continuidad\/planes$/, [200, [{ planId: '06000000-0000-4000-8000-0000000000c1', proceso: 'Acreditación de cargas', rtoMinutos: 60, rpoMinutos: 15, proximaPrueba: dia(-178) }]])
      await iniciarSesionDePrueba(page, ['RESPONSABLE_RIESGOS', 'RIESGO_OPERATIVO_REGISTRAR'])
      await navegarSinRecargar(page, '/cumplimiento/continuidad')
      await page.getByRole('button', { name: 'Registrar una prueba' }).click()
      await page.getByLabel('Plan que se probó').selectOption({ index: 1 })
      await expect(page.getByLabel('Plan que se probó')).toContainText('Acreditación de cargas')
      await page.screenshot({ path: `../../.playwright/backoffice/visual/plazos/continuidad.${viewport.nombre}.${tema}.png` })
    })
  }
}
