import { expect, test } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * D35 · la pantalla de entregas ya no opera (los pasos manuales se retiraron): explica el camino automatico y remite a la
 * bandeja de desembolsos. Se verifica con el navegador real: contenido, enlace, consola sin errores, sin desborde en los
 * tres viewports y los dos temas, y contraste medido por axe en cada captura. Sin backend: la pantalla no hace llamadas.
 */
test.describe('entregas automaticas (D35)', () => {
  test('explica el camino, remite a desembolsos y no hace ninguna llamada de red', async ({ page }) => {
    const errores: string[] = []
    const llamadas: string[] = []
    page.on('console', (m) => m.type() === 'error' && errores.push(m.text()))
    page.on('pageerror', (e) => errores.push(e.message))
    page.on('request', (r) => /\/api\/v1\//.test(r.url()) && llamadas.push(`${r.method()} ${r.url()}`))
    await iniciarSesionDePrueba(page, ['ENTREGA_EJECUTAR'])
    const antes = llamadas.length
    await navegarSinRecargar(page, '/operacion/entregas')

    await expect(page.getByRole('heading', { level: 1, name: 'Entregas' })).toBeVisible()
    await expect(page.getByText('Nadie fondea, autoriza ni emite a mano')).toBeVisible()
    await expect(page.locator('ol.pasos li')).toHaveCount(4)
    await expect(page.locator('ap-mesa-de-entrega').locator('button, input, select, textarea, form')).toHaveCount(0)
    const enlace = page.getByRole('link', { name: 'Ver la bandeja de desembolsos' })
    await expect(enlace).toHaveAttribute('href', '/operacion/desembolsos')

    // Foco visible y alcanzable con el teclado.
    for (let i = 0; i < 60 && !(await enlace.evaluate((e) => e === document.activeElement)); i++) {
      await page.keyboard.press('Tab')
    }
    await expect(enlace).toBeFocused()
    const contorno = await enlace.evaluate((e) => getComputedStyle(e).outlineStyle)
    expect(contorno).not.toBe('none')

    // El shell hace sus propias lecturas (progreso de tutoriales, contadores); la pantalla no escribe ni llama a /entregas.
    expect(llamadas.slice(antes).filter((l) => /\/api\/v1\/entregas|^(POST|PUT|PATCH|DELETE) /.test(l))).toEqual([])
    expect(errores, 'consola sin errores').toEqual([])
  })

  for (const viewport of Object.keys(VIEWPORTS) as Viewport[]) {
    for (const tema of TEMAS) {
      test(`captura ${viewport} ${tema}: sin desborde y sin violaciones de contraste`, async ({ page }) => {
        await iniciarSesionDePrueba(page, ['ENTREGA_EJECUTAR'])
        await navegarSinRecargar(page, '/operacion/entregas')
        await expect(page.getByRole('heading', { level: 1, name: 'Entregas' })).toBeVisible()
        await capturar(page, 'd35', 'entregas-automaticas', viewport, tema)
      })
    }
  }
})
