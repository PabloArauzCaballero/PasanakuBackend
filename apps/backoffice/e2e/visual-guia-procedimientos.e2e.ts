import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba } from './apoyo/sesion-e2e'

/**
 * L14 · visual proof of the single procedures guide: the quiet «Ver procedimiento» link in the shell header and the
 * guide in /ayuda/procedimientos, 3 viewports × 2 themes. Backend: the Prism mock of the Playwright config (synthetic
 * data). Screenshots go to `.playwright/backoffice/visual/l14/` (gitignored, published as a CI/PR artifact).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const DIR = '../../.playwright/backoffice/visual/l14'

async function preparar(page: Page, v: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number], errores: string[]): Promise<void> {
  page.on('console', (m) => {
    if (m.type() === 'error' && !/40[0-9]|50[0-9]/.test(m.text())) errores.push(m.text())
  })
  page.on('pageerror', (e) => errores.push(e.message))
  await page.setViewportSize({ width: v.width, height: v.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
}

for (const v of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`«Ver procedimiento» lleva a la sección de la guía — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      await preparar(page, v, tema, errores)
      await iniciarSesionDePrueba(page, ['ver:ayuda'])

      const enlace = page.getByRole('link', { name: 'Ver procedimiento de esta pantalla' })
      await expect(enlace).toBeVisible()
      await page.screenshot({ path: `${DIR}/enlace-tablero.${v.nombre}.${tema}.png`, animations: 'disabled' })

      await enlace.click()
      await expect(page).toHaveURL(/\/ayuda\/procedimientos#proc-tablero$/)
      await expect(page.getByRole('heading', { level: 1, name: 'Guía de procedimientos' })).toBeVisible()
      await expect(page.locator('#proc-tablero')).toBeFocused()
      await expect(enlace).toHaveCount(0)
      await page.screenshot({ path: `${DIR}/guia-seccion.${v.nombre}.${tema}.png`, animations: 'disabled' })
      await page.screenshot({ path: `${DIR}/guia-completa.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })

      const anchoDePagina = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
      expect(anchoDePagina, 'sin desplazamiento horizontal').toBeLessThanOrEqual(0)
      expect(errores, 'consola sin errores inesperados').toEqual([])
    })
  }
}

/** El texto de los módulos trae rutas largas. Con otra fuente, más ancha que Inter, estiraban la página. */
for (const ancho of [390, 320]) {
  test(`la guía entra en ${ancho} px aunque no esté la fuente Inter`, async ({ page }) => {
    await page.setViewportSize({ width: ancho, height: 844 })
    await iniciarSesionDePrueba(page, ['ver:ayuda'])
    await page.getByRole('link', { name: 'Ver procedimiento de esta pantalla' }).click()
    await expect(page.locator('#proc-tablero')).toBeFocused()
    await page.addStyleTag({ content: 'ap-pantalla-guia-de-procedimientos * { font-family: monospace !important }' })
    const anchoDePagina = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
    expect(anchoDePagina, 'sin desplazamiento horizontal').toBeLessThanOrEqual(0)
  })
}
