import { expect, test, type Page } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { abrirSesionDePruebaYNavegar } from './apoyo/sesion-de-prueba'

/**
 * D-2 · la lista de campañas según el permiso: 3 viewports × 2 temas, con desborde y contraste medidos por `capturar`.
 * Quien administra publicidad crea y sigue sus campañas, sin «Revisar»; quien aprueba revisa y no crea.
 * **La respuesta de `publicidad` es un DOBLE DECLARADO** con la forma de `PaginaDeCampanas`; el permiso real lo prueban
 * `PublicidadControllerWebTest` y `PublicidadListadosWebTest`. Datos sintéticos.
 */
const campana = (n: number, nombre: string, estado: string, sinAutor = false) => ({
  campanaId: `00000000-0000-4000-8000-00000000000${n}`,
  cuentaPublicitariaId: '00000000-0000-4000-8000-0000000000c1',
  anuncianteId: '00000000-0000-4000-8000-0000000000a1',
  nombre,
  objetivo: 'VISIBILIDAD_MARCA',
  presupuestoTotal: { monto: '500.00', moneda: 'BOB' },
  presupuestoConsumido: { monto: '120.50', moneda: 'BOB' },
  fechaInicio: '2026-12-26T04:00:00Z',
  fechaFin: null,
  estado,
  aprobadaPor: null,
  sinAutor,
})
const PAGINA = { items: [campana(1, 'Útiles escolares sintéticos', 'EN_REVISION'), { ...campana(2, 'Ferretería sintética de fin de año', 'EN_REVISION'), presupuestoTotal: { monto: '12500.00', moneda: 'BOB' }, presupuestoConsumido: { monto: '1120.50', moneda: 'BOB' } }], proximoFecha: null, proximoId: null }
const DE_ANTES = { items: [campana(3, 'Feria de invierno', 'EN_REVISION', true), campana(4, 'Vuelta a clases', 'EN_REVISION', true)], proximoFecha: null, proximoId: null }

async function abrir(page: Page, permiso: string, llega = true): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
  page.on('pageerror', (e) => errores.push(e.message))
  await page.route((u) => u.pathname.endsWith('/api/v1/publicidad/campanas'), (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(new URL(r.request().url()).searchParams.get('sinAutor') === 'true' ? DE_ANTES : PAGINA) }))
  await abrirSesionDePruebaYNavegar(page, ['ver:publicidad', permiso], 'oficial', '/publicidad/campanas')
  if (llega) await expect(page.getByText('Útiles escolares sintéticos')).toBeVisible()
  return errores
}

async function recorrer(page: Page, nombre: string): Promise<void> {
  for (const viewport of Object.keys(VIEWPORTS) as Viewport[]) for (const tema of TEMAS) await capturar(page, 'campanas', nombre, viewport, tema)
}

test('quien administra publicidad crea y sigue campañas, y no las revisa', async ({ page }) => {
  const errores = await abrir(page, 'PUBLICIDAD_ADMINISTRAR')
  await expect(page.getByRole('button', { name: 'Crear campaña' })).toBeVisible()
  await expect(page.getByRole('button', { name: /Revisar/ })).toHaveCount(0)
  const menu = page.getByRole('navigation')
  await expect(menu.getByRole('link', { name: 'Publicidad' }).first()).toBeVisible()
  await expect(page.getByRole('link', { name: 'Socios' })).toHaveCount(0)
  await recorrer(page, 'administrar')
  expect(errores, 'consola sin errores').toEqual([])
})

test('quien aprueba revisa campañas, y no las crea', async ({ page }) => {
  const errores = await abrir(page, 'PUBLICIDAD_APROBAR_CAMPANA')
  await expect(page.getByRole('button', { name: /Revisar/ }).first()).toBeVisible()
  await expect(page.getByRole('button', { name: 'Crear campaña' })).toHaveCount(0)
  await recorrer(page, 'aprobar')
  expect(errores, 'consola sin errores').toEqual([])
})

test('quien solo modera no llega a campañas: vuelve al tablero y el menú no se las ofrece', async ({ page }) => {
  await abrir(page, 'PUBLICIDAD_MODERAR', false)
  await page.waitForURL(/\/tablero/)
  await expect(page.getByRole('link', { name: 'Campañas', exact: true })).toHaveCount(0)
  await recorrer(page, 'sin-permiso')
})

test('las campañas sin autor registrado quedan en una lista aparte, para duplicarlas', async ({ page }) => {
  const errores = await abrir(page, 'PUBLICIDAD_ADMINISTRAR')
  await page.getByRole('combobox', { name: 'Autor' }).selectOption({ label: 'Sin autor' })
  await expect(page.getByText('Feria de invierno')).toBeVisible()
  await expect(page.getByText('Útiles escolares sintéticos')).toHaveCount(0)
  await expect(page.getByRole('button', { name: 'Duplicar Feria de invierno' })).toBeVisible()
  await recorrer(page, 'sin-autor')
  expect(errores, 'consola sin errores').toEqual([])
})

for (const permiso of ['PUBLICIDAD_ADMINISTRAR', 'PUBLICIDAD_APROBAR_CAMPANA']) {
  test(`el presupuesto se lee entero en tablet, con una letra más ancha (${permiso})`, async ({ page }) => {
    await abrir(page, permiso)
    await page.setViewportSize(VIEWPORTS.tablet)
    // La pantalla usa la letra del sistema: DejaVu Sans es la más ancha de las que hay donde corre el CI.
    await page.addStyleTag({ content: "* { font-family: 'DejaVu Sans', sans-serif !important; }" })
    await expect.poll(() => page.locator('.desplazable').evaluate((m) => m.scrollWidth - m.clientWidth), 'las acciones no tapan importes').toBeLessThanOrEqual(0)
    for (const importe of await page.locator('td ap-monto').all()) {
      const entero = await importe.evaluate((m) => {
        const r = m.getBoundingClientRect()
        return [r.left + 1, r.right - 1].every((x) => m.contains(document.elementFromPoint(x, r.top + r.height / 2)))
      })
      expect(entero, 'el importe se ve de punta a punta').toBe(true)
    }
  })
}
