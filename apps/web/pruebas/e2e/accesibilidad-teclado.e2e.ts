import { expect, test } from '@playwright/test'
import { arbol, foco, sinViolacionesGraves, tabularHasta } from './accesibilidad-apoyo'

/**
 * H12.S1.M4 · WCAG 2.2 AA del sitio público, contra el build SSR real: axe en claro Y oscuro (`accesibilidad.e2e.ts` solo
 * mide el claro) en inicio, descarga/alta e invitación; y el recorrido SOLO con teclado (enlace «Saltar al contenido»
 * primero, orden de la cabecera, foco visible en cada parada, Shift+Tab inverso). El árbol de accesibilidad de Chromium
 * (`ariaSnapshot`) es el DOBLE DECLARADO del lector de pantalla (regla 65). Lo que NO ejercita: TalkBack/VoiceOver
 * reales en un teléfono, ni zoom/reflujo al 400 %.
 */
const RUTAS = ['/', '/descargar', `/invitacion/${'a1'.repeat(16).replace(/(.{8})(.{4})(.{4})(.{4})(.{12})/, '$1-$2-$3-$4-$5')}/${'b2'.repeat(16).replace(/(.{8})(.{4})(.{4})(.{4})(.{12})/, '$1-$2-$3-$4-$5')}#t=${'c3'.repeat(32)}`]

for (const tema of ['light', 'dark'] as const) {
  for (const ruta of RUTAS) {
    test(`${ruta.replace(/#.*$/, '').replace(/[0-9a-f-]{36}/g, ':id')} · tema ${tema === 'light' ? 'claro' : 'oscuro'} · axe 0 serias/críticas`, async ({ page }) => {
      await page.goto(ruta)
      await page.evaluate((t) => document.documentElement.setAttribute('data-theme', t), tema)
      await page.emulateMedia({ colorScheme: tema })
      await expect(page.locator('h1')).toHaveCount(1)
      await sinViolacionesGraves(page, `${ruta} ${tema}`)
    })
  }
}

test('inicio · SOLO teclado: «Saltar al contenido» primero y lleva el foco al contenido; luego marca → menú en orden, con foco visible; Shift+Tab inverso', async ({ page }) => {
  const consola: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') consola.push(m.text()) })
  await page.goto('/')
  await page.keyboard.press('Tab')
  const primero = await foco(page)
  expect(primero.nombre).toBe('Saltar al contenido')
  expect(primero.visible, 'el enlace de salto debe verse al recibir foco').toBe(true)
  await page.keyboard.press('Enter')
  await expect(page).toHaveURL(/#contenido$/)
  await page.keyboard.press('Tab')
  expect((await foco(page)).nombre, 'tras saltar, el siguiente Tab cae DENTRO del contenido, no vuelve a la cabecera').not.toMatch(/^(AportaYa, inicio|Cómo funciona|Tarifas)$/)
  await page.goto('/')
  // La cabecera trae este botón recién cuando el navegador queda libre (`@defer (on idle)` en `cabecera.ts`). El orden que se
  // mide es el de la cabecera completa: si se tabula antes de que llegue, el recorrido pasa de «Guía» a «Crear mi grupo».
  await expect(page.getByRole('banner').getByRole('button', { name: 'Cómo funciona esta pantalla' })).toBeVisible()
  await page.keyboard.press('Tab')
  const menu = await tabularHasta(page, (f) => f.nombre === 'Crear mi grupo')
  expect(menu.map((p) => p.nombre)).toEqual(['AportaYa, inicio', 'Cómo funciona', 'Tarifas', 'Transparencia', 'Seguridad', 'Preguntas', 'Guía', 'Cómo funciona esta pantalla', 'Crear mi grupo'])
  expect(menu.every((p) => p.visible)).toBe(true)
  const vuelta = await tabularHasta(page, (f) => f.nombre === 'AportaYa, inicio', { atras: true })
  expect(vuelta.map((p) => p.nombre)).toEqual(['Crear mi grupo', 'Cómo funciona esta pantalla', 'Guía', 'Preguntas', 'Seguridad', 'Transparencia', 'Tarifas', 'Cómo funciona', 'AportaYa, inicio'].slice(1))
  expect(consola).toEqual([])
})

test('inicio · SOLO teclado: si el botón de ayuda llega tarde, el foco no salta ni se pierde, y Shift+Tab lo encuentra', async ({ page }) => {
  // El navegador «queda libre» cuando la prueba lo decide: así el botón llega siempre con el foco ya puesto más adelante.
  await page.addInitScript(() => {
    let libre = false
    const pendientes: IdleRequestCallback[] = []
    const correr = (c: IdleRequestCallback) => c({ didTimeout: false, timeRemaining: () => 50 })
    window.requestIdleCallback = (c) => (libre ? window.setTimeout(correr, 0, c) : pendientes.push(c))
    addEventListener('quedar-libre', () => { libre = true; pendientes.splice(0).forEach(correr) })
  })
  await page.goto('/')
  const ayuda = page.getByRole('banner').getByRole('button', { name: 'Cómo funciona esta pantalla' })
  await page.keyboard.press('Tab')
  await tabularHasta(page, (f) => f.nombre === 'Crear mi grupo')
  await expect(ayuda).toHaveCount(0)
  await page.evaluate(() => dispatchEvent(new Event('quedar-libre')))
  await expect(ayuda).toBeVisible()
  expect(await foco(page), 'el foco sigue donde la persona lo dejó').toMatchObject({ nombre: 'Crear mi grupo', visible: true })
  await page.keyboard.press('Shift+Tab')
  expect(await foco(page)).toMatchObject({ nombre: 'Cómo funciona esta pantalla', visible: true })
})

test('inicio · árbol de accesibilidad (doble del lector): puntos de referencia con nombre, un solo h1 y la captura con texto alternativo', async ({ page }) => {
  await page.goto('/')
  const arb = await arbol(page.locator('body'))
  expect(arb).toContain('link "Saltar al contenido"')
  await expect(page.getByRole('banner').getByRole('navigation', { name: 'Principal' })).toBeVisible()
  await expect(page.getByRole('main').getByRole('heading', { level: 1 })).toHaveCount(1)
  await expect(page.getByRole('main').getByRole('img', { name: /^Ejemplo de la pantalla de inicio de AportaYa, con datos inventados/ })).toBeVisible()
  expect(arb).toMatch(/link "Crear mi grupo"/)
})
