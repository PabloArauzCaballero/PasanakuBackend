import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * L10 · cuatro ojos visible en parámetros: bandeja, propuesta propia, rechazo con motivo y estados, en 3 viewports
 * × 2 temas. Red simulada declarada (regla 65): el contrato es tarifas 5.1.0; la persistencia del rechazo la prueban
 * CU132RechazoTest (PostgreSQL) y RechazoDeParametroWebTest (HTTP). Operadores, valores y motivos sintéticos.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const CAPTURAS = '../../.playwright/backoffice/visual/l10'
const BASE = '**/tarifas/parametros'
const YO = 'e2e-operador' // el `sub` del token de iniciarSesionDePrueba
const OTRA = 'c1320000-0000-4000-8000-00000000b002'
const MOTIVO = 'La referencia del acta no coincide con el valor propuesto.'
const v = (id: string, valor: string, estado: string, vigenteDesde: string, extra: Record<string, unknown> = {}) =>
  ({ id, codigo: 'DIAS_DE_GRACIA', valor, moneda: null, nivel: null, vigenteDesde, estado, propuestoPor: OTRA, aprobadoPor: null, ...extra })
const APLICADA = v('v-1', '5.000000', 'APROBADA', '2026-10-01T00:00:00Z', { propuestoPor: YO, aprobadoPor: OTRA })
const DE_OTRA = v('v-2', '6.000000', 'PROPUESTA', '2030-01-01T00:00:00Z')
const MIA = v('v-3', '7.000000', 'PROPUESTA', '2030-02-01T00:00:00Z', { propuestoPor: YO })
const PARAMETROS = [
  { codigo: 'DIAS_DE_GRACIA', descripcion: 'Días de gracia', unidad: 'DIAS', porNivel: false, vigentes: [APLICADA], propuestas: [DE_OTRA, MIA] },
  { codigo: 'MORA_SIN_UNIDAD', descripcion: 'Parámetro sin unidad decidida', unidad: null, porNivel: false, vigentes: [], propuestas: [] },
]
const HISTORIAL = [MIA, DE_OTRA, v('v-4', '8.000000', 'APROBADA', '2099-01-01T00:00:00Z', { aprobadoPor: YO }), APLICADA, v('v-0', '4.000000', 'RECHAZADA', '2026-09-01T00:00:00Z', { rechazadoPor: YO, motivoRechazo: MOTIVO })]
const NOMBRES = [{ usuarioId: OTRA, nombre: 'Luis Fernando Mamani Choque' }]

async function abrir(page: Page): Promise<void> {
  await page.route('**/grupos/backoffice**', (route) => route.fulfill({ status: 200, json: [] }))
  await page.route('**/usuarios-internos/nombres', (route) => route.fulfill({ status: 200, json: NOMBRES }))
  await page.route(BASE, (route) => route.fulfill({ status: 200, json: PARAMETROS }))
  await page.route(`${BASE}/DIAS_DE_GRACIA/versiones`, (route) => route.fulfill({ status: 200, json: HISTORIAL }))
  await iniciarSesionDePrueba(page, ['TARIFARIO_ADMINISTRAR', 'TARIFARIO_PARAMETRO_DECIDIR'])
  await navegarSinRecargar(page, '/configuracion/parametros-financieros')
  await expect(page.getByRole('heading', { level: 1, name: 'Parámetros financieros' })).toBeVisible()
}

function vigilar(page: Page): string[] {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
  page.on('pageerror', (e) => errores.push(e.message))
  return errores
}

const desborde = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`L10 — bandeja, propuesta propia e historial ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = vigilar(page)
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema })
      await abrir(page)
      const bandeja = page.getByRole('region', { name: /Pendientes de mi aprobación/ })
      await expect(bandeja.getByRole('heading', { name: 'Pendientes de mi aprobación (1)' })).toBeVisible()
      await expect(bandeja.getByRole('button', { name: 'Rechazar' })).toHaveCount(1)
      await expect(page.getByText('La propusiste vos.').first()).toBeVisible()
      await expect(page.getByRole('button', { name: 'Proponer cambio' }).first()).toBeVisible()
      await expect(page.getByText('Todavía no tiene unidad decidida')).toBeVisible()
      await page.getByRole('button', { name: 'Ver historial completo' }).first().click()
      const tabla = page.getByRole('table')
      await expect(tabla.getByRole('row').filter({ hasText: '4.000000' })).toContainText(`Motivo: «${MOTIVO}»`)
      await expect(tabla.getByRole('row').filter({ hasText: '8.000000' })).toContainText('Aprobada · todavía no rige')
      await expect(tabla.getByRole('row').filter({ hasText: '5.000000' })).toContainText('Aplicada · rige')
      await page.evaluate(() => window.scrollTo(0, 0))
      await expect.poll(() => page.evaluate(() => window.scrollY)).toBe(0)
      await page.screenshot({ path: `${CAPTURAS}/datos.${viewport.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      expect(await desborde(page), 'sin desborde horizontal').toBeLessThanOrEqual(0)
      expect(errores, 'consola sin errores').toEqual([])
    })
  }
}

for (const [viewport, tema] of [[VIEWPORTS[0], 'dark'], [VIEWPORTS[2], 'light']] as const) {
  test(`L10 — rechazo con motivo: error en el campo, envío y aviso (${viewport.nombre} × ${tema})`, async ({ page }) => {
    const errores = vigilar(page)
    await page.setViewportSize({ width: viewport.width, height: viewport.height })
    await page.emulateMedia({ colorScheme: tema })
    let cuerpo: unknown = null
    await page.route('**/tarifas/parametros/versiones/v-2/rechazo', async (route) => {
      cuerpo = route.request().postDataJSON()
      await route.fulfill({ status: 200, json: { ...DE_OTRA, estado: 'RECHAZADA', rechazadoPor: YO, motivoRechazo: MOTIVO } })
    })
    await abrir(page)
    const disparador = page.getByRole('region', { name: /Pendientes de mi aprobación/ }).getByRole('button', { name: 'Rechazar' })
    await disparador.click()
    const dialogo = page.getByRole('dialog', { name: 'Rechazar la propuesta' })
    await expect(dialogo).toBeVisible()
    await dialogo.getByLabel('Motivo del rechazo').fill('corto')
    await dialogo.getByRole('button', { name: 'Rechazar propuesta' }).click()
    await expect(dialogo.getByLabel('Motivo del rechazo')).toHaveAttribute('aria-invalid', 'true')
    await expect(dialogo.getByText('Explicá el motivo con al menos 10 caracteres.')).toBeVisible()
    await page.screenshot({ path: `${CAPTURAS}/rechazo-error-de-campo.${viewport.nombre}.${tema}.png`, animations: 'disabled' })
    await dialogo.getByLabel('Motivo del rechazo').fill(MOTIVO)
    await dialogo.getByRole('button', { name: 'Rechazar propuesta' }).click()
    await expect(page.getByText('La propuesta quedó rechazada con su motivo.')).toBeVisible()
    await expect(dialogo).toBeHidden()
    expect(cuerpo).toEqual({ motivo: MOTIVO })
    expect(errores, 'consola sin errores').toEqual([])
  })
}

test('L10 — el diálogo de rechazo atrapa el foco, cierra con Escape y devuelve el foco (tablet claro)', async ({ page }) => {
  await page.setViewportSize({ width: 834, height: 1194 })
  await abrir(page)
  const disparador = page.getByRole('region', { name: /Pendientes de mi aprobación/ }).getByRole('button', { name: 'Rechazar' })
  await disparador.click()
  const dialogo = page.getByRole('dialog', { name: 'Rechazar la propuesta' })
  await expect(dialogo).toBeVisible()
  await expect.poll(() => dialogo.evaluate((d) => d.contains(document.activeElement))).toBe(true)
  await page.keyboard.press('Escape')
  await expect(dialogo).toBeHidden()
  await expect(disparador).toBeFocused()
})
