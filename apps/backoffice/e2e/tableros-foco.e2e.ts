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

/** Deja pasar el tiempo en que una tecla repetida no activa el botón al que acaba de llegar el foco (condición 316). */
const esperarElFreno = (page: Page): Promise<void> => page.clock.runFor(600)

test('armar con el teclado: después de agregar, mover y quitar, el foco sigue en su lugar', async ({ page }) => {
  await page.clock.install()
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
  await esperarElFreno(page)
  await page.keyboard.press('Enter')
  await expect.poll(() => enfocado(page)).toBe(nombres[2])
  await esperarElFreno(page)
  await page.keyboard.press('Enter')
  await expect.poll(() => enfocado(page)).toBe(nombres[3])
  await esperarElFreno(page)
  await expect(filas).toHaveCount(3)
  const [uno, dos, tres] = nombres.slice(0, 3).map((n) => n.replace('Agregar ', ''))

  await pulsar(page, `Subir ${tres}`, 'Shift+Tab')
  await expect.poll(() => enfocado(page), 'sigue en «Subir», que todavía sirve').toBe(`Subir ${tres}`)
  await page.keyboard.press('Enter')
  await expect(filas).toHaveText([tres!, uno!, dos!])
  await expect.poll(() => enfocado(page), 'quedó primera: «Subir» ya no sirve').toBe(`Bajar ${tres}`)
  await esperarElFreno(page)
  await page.keyboard.press('Enter')
  await expect(filas).toHaveText([uno!, tres!, dos!])
  await expect.poll(() => enfocado(page), 'sigue en «Bajar», que todavía sirve').toBe(`Bajar ${tres}`)
  await page.keyboard.press('Enter')
  await expect(filas).toHaveText([uno!, dos!, tres!])
  await expect.poll(() => enfocado(page), 'quedó última: «Bajar» ya no sirve').toBe(`Subir ${tres}`)
  await esperarElFreno(page)

  await pulsar(page, `Quitar ${dos}`, 'Shift+Tab')
  await expect.poll(() => enfocado(page), 'la fila que ocupó su lugar').toBe(`Quitar ${tres}`)
  await esperarElFreno(page)
  await page.keyboard.press('Enter')
  await expect.poll(() => enfocado(page), 'no hay fila siguiente').toBe('En tu tablero')
  await esperarElFreno(page)
  await pulsar(page, `Quitar ${uno}`)
  await expect(filas).toHaveCount(0)
  await expect.poll(() => enfocado(page)).toBe('En tu tablero')
})

/** Condición 316 · el foco pasa a otro botón, y el Enter que sobra no puede caer ahí. */
test('repetir o mantener Enter toca un solo indicador', async ({ page }) => {
  await page.clock.install()
  await servirTableros(page, [])
  await servir(page, '/indicadores', { cuerpo: FINANCIERO })
  await iniciarSesionDePrueba(page, ['TABLERO_FINANCIERO_VER'])
  await navegarSinRecargar(page, '/tablero/mios/nuevo')
  const agregables = page.getByRole('button', { name: /^Agregar / })
  const filas = page.locator('ap-lista-de-elegidos h3')
  await expect(agregables.first()).toBeVisible()
  const nombres = (await agregables.allTextContents()).map((n) => n.replace(/\s+/g, ' ').trim())
  const [uno, dos, tres] = nombres.slice(0, 3).map((n) => n.replace('Agregar ', ''))
  // Con el reloj quieto la pantalla se actualiza recién al avanzarlo: así «no pasó nada» se mira después de pintar, no antes.
  await page.clock.pauseAt(Date.now() + 60_000)
  const pintar = (): Promise<void> => page.clock.runFor(20)

  await pulsar(page, nombres[0]!)
  await pintar()
  expect(await enfocado(page)).toBe(nombres[1])
  await page.keyboard.press('Enter')
  await page.keyboard.press('Space')
  await pintar()
  await expect(filas, 'el Enter y el Espacio que sobran no agregan el de al lado').toHaveText([uno!])
  await esperarElFreno(page)

  await page.keyboard.down('Enter')
  await pintar()
  await expect(filas, 'pasado un momento, se sigue agregando').toHaveText([uno!, dos!])
  await esperarElFreno(page)
  await page.keyboard.down('Enter')
  await pintar()
  await page.keyboard.up('Enter')
  await expect(filas, 'la tecla apretada no agrega más').toHaveText([uno!, dos!])
  await page.keyboard.press('Enter')
  await pintar()
  await expect(filas).toHaveText([uno!, dos!, tres!])
  await esperarElFreno(page)

  await pulsar(page, `Subir ${dos}`, 'Shift+Tab')
  await pintar()
  expect(await enfocado(page), 'quedó primera').toBe(`Bajar ${dos}`)
  await page.keyboard.press('Enter')
  await pintar()
  await expect(filas, 'el que sobra no la devuelve a su lugar').toHaveText([dos!, uno!, tres!])
  await esperarElFreno(page)

  await pulsar(page, `Quitar ${dos}`)
  await pintar()
  expect(await enfocado(page)).toBe(`Quitar ${uno}`)
  await page.keyboard.press('Enter')
  await pintar()
  await expect(filas, 'el que sobra no quita la fila siguiente').toHaveText([uno!, tres!])
  await page.keyboard.press('Shift+Tab')
  expect(await enfocado(page)).toBe(`Bajar ${uno}`)
  await page.keyboard.press('Enter')
  await pintar()
  await expect(filas, 'a otro botón se llegó a propósito: ese anda enseguida').toHaveText([tres!, uno!])
})
