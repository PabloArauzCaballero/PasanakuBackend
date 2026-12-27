import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * Condición 133 · prueba visual de los retiros pendientes, en 3 viewports × 2 temas y sus estados (cargando, datos, vacío,
 * error, sin acceso). **Backend simulado, declarado**: respuestas de `page.route` con datos SINTÉTICOS con la forma de
 * `PaginaDeRetirosPendientes`. Prueba diseño, estados y consola; no el servicio.
 * Capturas en `.playwright/backoffice/visual/retiros-pendientes/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const

const PAGINA = {
  items: [
    { ordenId: 'aaaaaaaa-0000-4000-8000-000000000001', de: 'NEGOCIO', estado: 'AUTORIZADA', neto: { monto: '12450.00', moneda: 'BOB' }, solicitadoEn: '2026-12-22T09:15:00Z', horasEsperando: 77, noAntesDe: null, liberacion: 'FALTA_PROPONER' },
    { ordenId: 'aaaaaaaa-0000-4000-8000-000000000002', de: 'PERSONA', estado: 'EN_PROCESO', neto: { monto: '800.50', moneda: 'BOB' }, solicitadoEn: '2026-12-24T14:00:00Z', horasEsperando: 24, noAntesDe: null, liberacion: 'NO_HACE_FALTA' },
    { ordenId: 'aaaaaaaa-0000-4000-8000-000000000003', de: 'PERSONA', estado: 'AUTORIZADA', neto: { monto: '150.00', moneda: 'BOB' }, solicitadoEn: '2026-12-25T13:20:00Z', horasEsperando: 0, noAntesDe: '2099-12-26T13:20:00Z', liberacion: 'NO_HACE_FALTA' },
  ],
  proximoDespuesDe: '2026-12-25T13:20:00Z',
  proximoDespuesDeId: 'aaaaaaaa-0000-4000-8000-000000000003',
}
const VACIA = { items: [], proximoDespuesDe: null, proximoDespuesDeId: null }

const ESTADOS = [
  { nombre: 'datos', status: 200, cuerpo: PAGINA, espera: /3 días y 5 h/ },
  { nombre: 'vacio', status: 200, cuerpo: VACIA, espera: /No hay retiros esperando/ },
  { nombre: 'error', status: 500, cuerpo: { codigo: 'AP-GW-500', mensaje: 'crudo del backend', trazaId: 'traza-visual' }, espera: /no se pudo cargar la información/ },
  { nombre: 'sin-acceso', status: 403, cuerpo: { codigo: 'AP-GW-403', mensaje: 'x', trazaId: 't' }, espera: /No tenés acceso a esta bandeja/ },
] as const

async function abrir(page: Page, viewport: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number]): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/403|500/.test(m.text())) errores.push(m.text())
  })
  await page.setViewportSize({ width: viewport.width, height: viewport.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  await iniciarSesionDePrueba(page, ['AUDITORIA_LEER', 'RECARGA_VER', 'TESORERIA_OPERAR', 'TESORERIA'], 'TESORERIA')
  await navegarSinRecargar(page, '/operacion/retiros-pendientes')
  await expect(page.getByRole('heading', { level: 1, name: 'Retiros pendientes' })).toBeVisible()
  return errores
}

const captura = (nombre: string, viewport: string, tema: string) => ({ path: `../../.playwright/backoffice/visual/retiros-pendientes/${nombre}.${viewport}.${tema}.png`, fullPage: true })

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    for (const estado of ESTADOS) {
      test(`retiros pendientes ${estado.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        await page.route(/\/contabilidad\/retiros-pendientes(\?|$)/, (r) => r.fulfill({ status: estado.status, contentType: 'application/json', body: JSON.stringify(estado.cuerpo) }))
        const errores = await abrir(page, viewport, tema)
        await expect(page.getByText(estado.espera).first()).toBeVisible()
        const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
        expect(desborde, 'la página no se desplaza de costado').toBeLessThanOrEqual(0)
        await page.screenshot(captura(estado.nombre, viewport.nombre, tema))
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
    test(`retiros pendientes firmar — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      await page.route(/\/contabilidad\/retiros-pendientes(\?|$)/, (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(PAGINA) }))
      const errores = await abrir(page, viewport, tema)
      await page.getByRole('button', { name: /^Proponer liberación, retiro/ }).click()
      const dialogo = page.getByRole('dialog', { name: '¿Proponer la liberación de este retiro?' })
      await expect(dialogo.getByRole('button', { name: 'Firmar' })).toBeDisabled()
      await dialogo.getByText(/Declaro que no soy ni fui parte/).click()
      await expect(dialogo.getByRole('button', { name: 'Firmar' })).toBeEnabled()
      await page.screenshot({ ...captura('firmar', viewport.nombre, tema), fullPage: false })
      expect(errores, 'consola sin errores inesperados').toEqual([])
    })
    test(`retiros pendientes cargando — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      await page.route(/\/contabilidad\/retiros-pendientes(\?|$)/, () => new Promise<void>(() => {}))
      await abrir(page, viewport, tema)
      await expect(page.getByLabel(/Cargando retiros pendientes/)).toBeVisible()
      await page.screenshot(captura('cargando', viewport.nombre, tema))
    })
  }
}
