import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'
import { servirTableros } from './apoyo/tableros-propios-sinteticos'
import { FINANCIERO, servir } from './apoyo/tableros-sinteticos'

/**
 * CU-240 · quien arma con el teclado no pierde el lugar: después de cada acción el foco queda en algo que sigue en pantalla. Se
 * llega a todo con Tab, sin poner el foco por programa: si se pusiera, la prueba taparía justamente lo que busca. Las respuestas
 * son un DOBLE declarado.
 */
const enfocado = (page: Page): Promise<string> =>
  page.evaluate(() => (document.activeElement === document.body ? 'NADA' : (document.activeElement?.textContent ?? '').replace(/\s+/g, ' ').trim()))

async function pulsar(page: Page, nombre: string, tecla: 'Tab' | 'Shift+Tab' = 'Tab'): Promise<void> {
  for (let i = 0; i < 60; i++) {
    if ((await enfocado(page)) === nombre) {
      await page.keyboard.press('Enter')
      return
    }
    await page.keyboard.press(tecla)
  }
  throw new Error(`con ${tecla} no se llega a «${nombre}»`)
}

test('armar con el teclado: después de agregar, mover y quitar, el foco sigue en su lugar', async ({ page }) => {
  await servirTableros(page, [])
  await servir(page, '/indicadores', { cuerpo: FINANCIERO })
  await iniciarSesionDePrueba(page, ['TABLERO_FINANCIERO_VER'])
  await navegarSinRecargar(page, '/tablero/mios/nuevo')
  await expect(page.getByRole('button', { name: 'Agregar Saldo cargado', exact: true })).toBeVisible()
  const agregables = page.getByRole('button', { name: /^Agregar / })
  const filas = page.locator('ap-lista-de-elegidos h3')

  const nombres = (await agregables.allTextContents()).map((n) => n.replace(/\s+/g, ' ').trim())
  expect(nombres.length).toBeGreaterThan(3)
  await pulsar(page, nombres[0]!)
  await expect.poll(() => enfocado(page), 'el «Agregar» siguiente').toBe(nombres[1])
  await page.keyboard.press('Enter')
  await expect.poll(() => enfocado(page)).toBe(nombres[2])
  await page.keyboard.press('Enter')
  await expect.poll(() => enfocado(page)).toBe(nombres[3])
  await expect(filas).toHaveCount(3)
  const [uno, dos, tres] = nombres.slice(0, 3).map((n) => n.replace('Agregar ', ''))

  await pulsar(page, `Subir ${tres}`, 'Shift+Tab')
  await expect.poll(() => enfocado(page), 'sigue en «Subir», que todavía sirve').toBe(`Subir ${tres}`)
  await page.keyboard.press('Enter')
  await expect(filas).toHaveText([tres!, uno!, dos!])
  await expect.poll(() => enfocado(page), 'quedó primera: «Subir» ya no sirve').toBe(`Bajar ${tres}`)
  await page.keyboard.press('Enter')
  await expect(filas).toHaveText([uno!, tres!, dos!])
  await expect.poll(() => enfocado(page), 'sigue en «Bajar», que todavía sirve').toBe(`Bajar ${tres}`)
  await page.keyboard.press('Enter')
  await expect(filas).toHaveText([uno!, dos!, tres!])
  await expect.poll(() => enfocado(page), 'quedó última: «Bajar» ya no sirve').toBe(`Subir ${tres}`)

  await pulsar(page, `Quitar ${dos}`, 'Shift+Tab')
  await expect.poll(() => enfocado(page), 'la fila que ocupó su lugar').toBe(`Quitar ${tres}`)
  await page.keyboard.press('Enter')
  await expect.poll(() => enfocado(page), 'no hay fila siguiente').toBe('En tu tablero')
  await pulsar(page, `Quitar ${uno}`)
  await expect(filas).toHaveCount(0)
  await expect.poll(() => enfocado(page)).toBe('En tu tablero')
})
