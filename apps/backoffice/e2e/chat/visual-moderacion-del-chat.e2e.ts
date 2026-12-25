import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'
import { vigilarRed } from '../socios/doble-del-alta'
import { estadoInicial, instalarDoble } from './doble-de-denuncias'

/**
 * MKT Ola 3 · H3.S5.M2 — Prueba visual de la moderación del chat en 3 viewports (360×800, 768×1024, 1280×800) × 2 temas, con
 * movimiento reducido y **backend simulado** (`doble-de-denuncias.ts`). Capturas en `.playwright/backoffice/visual/chat/`
 * (gitignored). Cada captura exige consola sin errores y que la página no se desborde a lo ancho.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 360, height: 800 },
  { nombre: 'tablet', width: 768, height: 1024 },
  { nombre: 'escritorio', width: 1280, height: 800 },
] as const
const TEMAS = ['light', 'dark'] as const
const DIR = '../../.playwright/backoffice/visual/chat'

async function preparar(page: Page, v: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number]): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errores.push(m.text())
  })
  await page.setViewportSize({ width: v.width, height: v.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  return errores
}

async function foto(page: Page, nombre: string, v: (typeof VIEWPORTS)[number], tema: string): Promise<void> {
  const ancho = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  expect(ancho, 'la página no se desborda a lo ancho').toBeLessThanOrEqual(0)
  await page.screenshot({ path: `${DIR}/${nombre}.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
}

for (const v of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`chat visual — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores = await preparar(page, v, tema)
      const red = vigilarRed(page)
      await instalarDoble(page)
      await iniciarSesionDePrueba(page, ['CONVERSACIONES_MODERAR'])
      await navegarSinRecargar(page, '/publicidad/chat')
      await expect(page.getByText('Comprá ya, oferta sintética única')).toBeVisible()
      await foto(page, 'lista', v, tema)

      await page.getByRole('button', { name: 'Revisar la denuncia por spam' }).click()
      await expect(page.getByRole('dialog', { name: 'Revisar denuncia' }).getByText('Mensaje denunciado')).toBeVisible()
      await foto(page, 'ficha', v, tema)

      await page.getByRole('dialog', { name: 'Revisar denuncia' }).getByRole('button', { name: 'Procedente: retirar el mensaje' }).click()
      await page.getByLabel('Motivo de tu decisión').fill('Publicidad no solicitada repetida')
      await foto(page, 'dialogo', v, tema)
      expect(errores).toEqual([])
      expect(red, `respuestas 4xx/5xx: ${red.join(' | ')}`).toEqual([])
    })

    test(`chat visual estados — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores = await preparar(page, v, tema)
      const red = vigilarRed(page)
      const vacio = estadoInicial()
      vacio.denuncias = []
      await instalarDoble(page, {}, vacio)
      await iniciarSesionDePrueba(page, ['CONVERSACIONES_MODERAR'])
      await navegarSinRecargar(page, '/publicidad/chat')
      await expect(page.getByText('No hay denuncias abiertas.')).toBeVisible()
      await foto(page, 'vacio', v, tema)
      expect(errores).toEqual([])
      expect(red).toEqual([])
    })

    test(`chat visual error — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores = await preparar(page, v, tema)
      const red = vigilarRed(page)
      await instalarDoble(page, { lista: 500 })
      await iniciarSesionDePrueba(page, ['CONVERSACIONES_MODERAR'])
      await navegarSinRecargar(page, '/publicidad/chat')
      await expect(page.getByRole('button', { name: /Volver a intentar|Reintentar/ })).toBeVisible()
      await foto(page, 'error', v, tema)
      expect(errores).toEqual([])
      expect(red).toEqual(['500 GET /api/v1/conversaciones/denuncias'])
    })
  }
}
