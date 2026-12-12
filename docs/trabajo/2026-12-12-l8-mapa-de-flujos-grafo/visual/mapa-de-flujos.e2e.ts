import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../../../../apps/backoffice/e2e/apoyo/sesion-e2e'

/**
 * L8 · visual proof of /sistemas/flujos as a graph: 3 viewports × 2 themes, the node → operation link and the zoom
 * keys. The flow catalog is static data bundled with the backoffice (flujos.json): nothing here is mocked except the
 * session double that every backoffice e2e uses. Screenshots go to .playwright/backoffice/visual/mapa-de-flujos/.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const PERMISOS = ['ver:sistemas', 'ADMIN_PLATAFORMA']
const SALIDA = '../../.playwright/backoffice/visual/mapa-de-flujos'

async function abrir(page: Page, ruta: string): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text().slice(0, 200)) })
  page.on('pageerror', (e) => errores.push(e.message))
  await iniciarSesionDePrueba(page, PERMISOS)
  await navegarSinRecargar(page, ruta)
  return errores
}

for (const vp of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`grafo de flujo — ${vp.nombre} × ${tema}`, async ({ page }) => {
      await page.setViewportSize({ width: vp.width, height: vp.height })
      await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
      const errores = await abrir(page, '/sistemas/flujos?flujo=creacion-y-sorteo-grupo')
      const visor = page.getByRole('region', { name: /Grafo del flujo/ })
      await expect(visor).toBeVisible()
      await expect(page.getByRole('heading', { name: /grupo/i, level: 2 })).toBeVisible()
      await expect(page.locator('ap-nodo-de-flujo')).toHaveCount(12)
      // The viewer opens on the first step, also when the graph is wider than the screen.
      const caja = (await visor.boundingBox())!
      const primero = (await page.getByRole('link', { name: /Paso crear-grupo/ }).boundingBox())!
      expect(primero.x).toBeGreaterThanOrEqual(caja.x)
      expect(primero.x + primero.width).toBeLessThanOrEqual(caja.x + caja.width + 1)
      await page.screenshot({ path: `${SALIDA}/grafo-${vp.nombre}-${tema}.png`, fullPage: true, animations: 'disabled' })
      if (vp.nombre === 'movil') {
        await page.getByRole('button', { name: 'Ajustar al ancho' }).click()
        await page.screenshot({ path: `${SALIDA}/grafo-ajustado-${vp.nombre}-${tema}.png`, fullPage: true, animations: 'disabled' })
      }
      expect(errores).toEqual([])
    })
  }
}

test('un nodo con operación abre su ficha, y el zoom responde al teclado', async ({ page }) => {
  const errores = await abrir(page, '/sistemas/flujos?flujo=entrega-del-turno')
  const visor = page.getByRole('region', { name: /Grafo del flujo/ })
  await visor.focus()
  await page.keyboard.press('-')
  await expect(page.locator('.controles .nivel')).toHaveText('80 %')
  await page.keyboard.press('0')
  await expect(page.locator('.controles .nivel')).toHaveText('100 %')
  await page.keyboard.press('Tab')
  const nodo = page.getByRole('link', { name: /Paso fondear-pozo/ })
  await expect(nodo).toBeVisible()
  await nodo.focus()
  await page.keyboard.press('Enter')
  await expect(page).toHaveURL(/\/sistemas\/operaciones\/entregas-fondearPozo$/)
  await expect(page.getByText('fondearPozo').first()).toBeVisible()
  expect(errores).toEqual([])
})
