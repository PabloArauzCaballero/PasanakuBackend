import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-14 (R-BIL-65) y CU-145 (R-PUB-54) · prueba visual del permiso de una sola devolución y de la firma sin declaración, en 3
 * viewports × 2 temas. **Backend simulado, declarado**: `page.route` con datos SINTÉTICOS. Prueba diseño, estados y consola.
 * Capturas en `.playwright/backoffice/visual/firmas-de-un-negocio/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const SOLICITUD = 'eeeeeeee-0000-4000-8000-000000000084'
const DETALLE = { solicitudId: SOLICITUD, socioId: SOLICITUD, estado: 'SIN_PEDIR', monto: { monto: '250.00', moneda: 'BOB' }, destinos: [{ billeteraId: SOLICITUD, tipo: 'PERSONA', monto: { monto: '250.00', moneda: 'BOB' } }] }
const PAGINA = {
  items: [{ ordenId: 'aaaaaaaa-0000-4000-8000-000000000001', de: 'NEGOCIO', estado: 'AUTORIZADA', neto: { monto: '12450.00', moneda: 'BOB' }, solicitadoEn: '2026-12-22T09:15:00Z', horasEsperando: 77, noAntesDe: null, liberacion: 'FALTA_PROPONER' }],
  proximoDespuesDe: null,
  proximoDespuesDeId: null,
}

async function abrir(page: Page, vp: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number], permisos: string[], ruta: string): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error' && !/422/.test(m.text())) errores.push(m.text()) })
  await page.setViewportSize({ width: vp.width, height: vp.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  await iniciarSesionDePrueba(page, permisos, permisos[0]!)
  await navegarSinRecargar(page, ruta)
  return errores
}
const foto = async (page: Page, nombre: string, vp: string, tema: string) => {
  const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  expect(desborde, 'la página no se desplaza de costado').toBeLessThanOrEqual(0)
  await page.screenshot({ path: `../../.playwright/backoffice/visual/firmas-de-un-negocio/${nombre}.${vp}.${tema}.png` })
}

for (const vp of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`permiso de devolución — ${vp.nombre} × ${tema}`, async ({ page }) => {
      await page.route('**/permiso-de-devolucion', (r) =>
        r.request().method() === 'GET' ? r.fulfill({ status: 200, json: DETALLE }) : r.fulfill({ status: 201, json: { solicitudId: SOLICITUD, socioId: SOLICITUD, estado: 'PEDIDO' } }))
      const errores = await abrir(page, vp, tema, ['CUMPLIMIENTO_CASOS_DECIDIR', 'ver:cumplimiento'], '/cumplimiento/devoluciones')
      await expect(page.getByRole('heading', { level: 1, name: 'Devolución de un negocio en revisión' })).toBeVisible()
      await expect(page.getByRole('button', { name: 'Pedir el permiso' })).toHaveCount(0)
      await page.getByRole('button', { name: 'Ver lo que se va a firmar' }).click()
      await expect(page.getByText(/no tiene la forma de una solicitud/)).toBeVisible()
      await foto(page, 'permiso-errores', vp.nombre, tema)
      await page.getByLabel('Número de la solicitud de reverso').fill(SOLICITUD)
      await page.getByRole('button', { name: 'Ver lo que se va a firmar' }).click()
      await expect(page.getByText('Bs 250,00', { exact: true }), 'el importe y a dónde vuelve').toHaveCount(2)
      await page.getByLabel('Por qué tiene que salir esta devolución').fill('Compra sintética no entregada, se devuelve')
      await page.getByRole('button', { name: 'Pedir el permiso' }).click()
      await expect(page.getByText(/Quedó pedido/)).toBeVisible()
      await foto(page, 'permiso-pedido', vp.nombre, tema)
      expect(errores).toEqual([])
    })
    test(`firma sin declaración — ${vp.nombre} × ${tema}`, async ({ page }) => {
      await page.route(/\/contabilidad\/retiros-pendientes(\?|$)/, (r) => r.fulfill({ status: 200, json: PAGINA }))
      await page.route('**/retiros-pendientes/*/titular', (r) => r.fulfill({ status: 200, json: { ordenId: PAGINA.items[0]!.ordenId, titular: 'Negocio de Prueba SRL', socioId: SOLICITUD } }))
      await page.route('**/retiros-pendientes/liberaciones', (r) => r.fulfill({ status: 422, json: { codigo: 'AP-CU11-29', mensaje: 'x', trazaId: 't' } }))
      await page.route('**/declaraciones-sin-vinculo', (r) => r.fulfill({ status: 201, json: { socioId: SOLICITUD, venceEn: '2027-12-30T00:00:00Z' } }))
      const errores = await abrir(page, vp, tema, ['AUDITORIA_LEER', 'TESORERIA_OPERAR'], '/operacion/retiros-pendientes')
      await page.getByRole('button', { name: /^Proponer liberación, retiro/ }).click()
      const dialogo = page.getByRole('dialog')
      await dialogo.getByText(/Declaro que no soy ni fui parte/).click()
      await dialogo.getByRole('button', { name: 'Firmar' }).click()
      await expect(dialogo.getByRole('button', { name: 'Declarar que no tengo relación' })).toBeVisible()
      await foto(page, 'falta-declarar', vp.nombre, tema)
      await dialogo.getByRole('button', { name: 'Declarar que no tengo relación' }).click()
      await expect(dialogo.getByText(/Quedó declarado por un año/)).toBeVisible()
      await foto(page, 'declarado', vp.nombre, tema)
      expect(errores).toEqual([])
    })
  }
}
