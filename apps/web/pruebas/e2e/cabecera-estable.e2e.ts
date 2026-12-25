import { expect, test } from '@playwright/test'

/**
 * El botón de ayuda de la cabecera llega cuando el navegador queda libre (`@defer (on idle)`). Al llegar no puede mover la
 * cabecera ni achicar «Crear mi grupo»: quien estaba por tocar un botón tocaría otro. Se mide antes y después de soltarlo.
 */
for (const [ancho, ruta] of [[320, '/'], [360, '/'], [768, '/'], [1024, '/'], [1440, '/'], [360, '/privacidad'], [1440, '/privacidad']] as const) {
  test(`cabecera a ${ancho} px en ${ruta}: la ayuda llega sin mover nada y la página no se desborda`, async ({ page }) => {
    await page.setViewportSize({ width: ancho, height: 900 })
    await page.addInitScript(() => {
      let libre = false
      const pendientes: IdleRequestCallback[] = []
      const correr = (c: IdleRequestCallback) => c({ didTimeout: false, timeRemaining: () => 50 })
      window.requestIdleCallback = (c) => (libre ? window.setTimeout(correr, 0, c) : pendientes.push(c))
      addEventListener('quedar-libre', () => { libre = true; pendientes.splice(0).forEach(correr) })
    })
    await page.goto(ruta)
    await page.evaluate(() => document.fonts.ready)
    const cabecera = page.getByRole('banner')
    const lanzador = cabecera.locator('ap-lanzador-de-tutorial')
    const medidas = () => cabecera.evaluate((c) => [c, ...c.querySelectorAll('a')].map((e) => { const r = e.getBoundingClientRect(); return [r.x, r.y, r.width, r.height].map(Math.round) }))
    await expect(lanzador).toHaveCount(0)
    const antes = await medidas()
    await page.evaluate(() => dispatchEvent(new Event('quedar-libre')))
    await expect(lanzador).toBeAttached()
    const ayuda = cabecera.getByRole('button', { name: 'Cómo funciona esta pantalla' })
    if (ruta === '/') await expect(ayuda).toBeVisible()
    expect(await medidas()).toEqual(antes)
    expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth), 'desborde horizontal').toBeLessThanOrEqual(0)
    if (ruta === '/') {
      const caja = await ayuda.boundingBox()
      expect(Math.min(caja!.width, caja!.height), 'área táctil').toBeGreaterThanOrEqual(44)
      await ayuda.focus()
      await expect(page.getByRole('tooltip')).toBeVisible()
      expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth), 'desborde con el globo abierto').toBeLessThanOrEqual(0)
    }
  })
}
