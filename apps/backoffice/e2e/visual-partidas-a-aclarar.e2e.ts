import { ejemploDe } from '@aportaya/simulado'
import { expect, test, type Page } from '@playwright/test'
import { permisosDeCargo } from './apoyo/cargos'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-29 · «Partidas a aclarar» con los permisos de los cargos reales que preparan (Tesorería) y autorizan (Contabilidad).
 * Las respuestas son un DOBLE con la forma del contrato y datos sintéticos: prueba la pantalla, no el servicio.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 360, height: 780 },
  { nombre: 'angosto', width: 700, height: 900 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const id = (n: number) => `29000000-0000-4000-8000-0000000000${String(n).padStart(2, '0')}`
const partida = (n: number, cambios: object = {}) => ({ partidaId: id(n), grupoId: id(n + 10), monto: '37.50', moneda: 'BOB', origen: 'APORTE', propuesta: false, propuestaPorMi: false, conQuienDevolver: true, ...cambios })
const DATOS = { partidas: [partida(1), partida(2, { origen: 'REPOSICION', monto: '1250.00', propuesta: true }), partida(3, { origen: 'SOBRANTE', monto: '0.40', conQuienDevolver: false }), partida(4, { propuesta: true, propuestaPorMi: true })] }
const VISTAS = [
  { nombre: 'datos', status: 200, cuerpo: DATOS, espera: 'No consta quién la pagó' },
  { nombre: 'vacio', status: 200, cuerpo: { partidas: [] }, espera: 'No hay partidas a aclarar.' },
  { nombre: 'apagado', status: 422, cuerpo: { codigo: 'AP-CU29-08', mensaje: 'crudo', trazaId: 'traza-visual' }, espera: 'Las partidas a aclarar están apagadas.' },
  { nombre: 'error', status: 500, cuerpo: { codigo: 'AP-GW-500', mensaje: 'crudo', trazaId: 'traza-visual' }, espera: 'Volver a intentar' },
  { nombre: 'cargando', status: 0, cuerpo: {}, espera: 'Partidas a aclarar' },
] as const

const foto = (nombre: string) => ({ path: `../../.playwright/backoffice/visual/partidas/${nombre}.png`, fullPage: true })

/** `status: 0` deja el pedido sin contestar: la pantalla se queda cargando. */
async function abrir(page: Page, cargo: string, status: number, cuerpo: unknown): Promise<void> {
  await page.route(/\/garantia\/partidas-a-aclarar(\?|$)/, (r) => (status === 0 ? undefined : r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) })))
  // Dos pedidos del marco, no de la pantalla: con su doble, la corrida no depende de qué versión del simulado esté arriba.
  await page.route(/\/sesion\/correo$/, (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ confirmado: true, destinoEnmascarado: null }) }))
  await page.route(/\/billetera\/simulaciones(\?|$)/, (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(ejemploDe('nucleo-financiero', 'verSimulaciones', 'ok').cuerpo) }))
  await iniciarSesionDePrueba(page, permisosDeCargo(cargo), cargo)
  await navegarSinRecargar(page, '/operacion/partidas-a-aclarar')
  await expect(page.getByRole('heading', { level: 1, name: 'Partidas a aclarar' })).toBeVisible()
}

/** En tabla, la columna fija «Acciones» no tapa ninguna situación y el identificador no invade la columna de al lado. */
async function nadaTapado(page: Page): Promise<void> {
  const problemas = await page.evaluate(() =>
    [...document.querySelectorAll('tbody tr')].flatMap((fila, n) => {
      const [grupo, monto, situacion, acciones] = [...fila.querySelectorAll('td')]
      const chip = situacion!.querySelector('ap-chip-estado')!.getBoundingClientRect()
      const codigo = grupo!.querySelector('code')!
      const caja = codigo.getBoundingClientRect()
      const datos = `fila ${n} chip ${Math.round(chip.right)}/${Math.round(acciones!.getBoundingClientRect().left)} codigo ${Math.round(caja.right)}/${Math.round(monto!.getBoundingClientRect().left)} ancho ${Math.round(caja.width)}`
      return chip.right > acciones!.getBoundingClientRect().left + 1 || caja.right > monto!.getBoundingClientRect().left + 1 ? [datos] : []
    }),
  )
  expect(problemas, 'nada tapado en la tabla').toEqual([])
}

const sinDesborde = async (page: Page) => expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), 'sin desborde').toBeLessThanOrEqual(0)

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    const preparar = async (page: Page) => {
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
    }

    for (const vista of VISTAS) {
      test(`Tesorería: ${vista.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !/422|500/.test(m.text())) errores.push(m.text())
        })
        await preparar(page)
        await abrir(page, 'TESORERIA', vista.status, vista.cuerpo)
        await expect(page.getByText(vista.espera).locator('visible=true').first()).toBeVisible()
        await expect(page.getByText('crudo')).toHaveCount(0)
        if (vista.nombre === 'datos' && viewport.width > 640) await nadaTapado(page)
        await sinDesborde(page)
        await page.screenshot(foto(`${vista.nombre}.${viewport.nombre}.${tema}`))
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }

    test(`Contabilidad autoriza solo con el teclado — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      await preparar(page)
      let enviados = 0
      await page.route(/\/autorizacion$/, (r) => {
        enviados++
        return r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ partidaId: id(2), yaEstaba: false }) })
      })
      await abrir(page, 'CONTABILIDAD', 200, DATOS)
      await expect(page.getByRole('button', { name: 'Proponer', exact: true })).toHaveCount(0)
      const autorizar = page.getByRole('button', { name: 'Autorizar', exact: true }).locator('visible=true')
      await autorizar.focus()
      await page.keyboard.press('Enter')
      const dialogo = page.getByRole('dialog')
      await expect(dialogo).toContainText('Billetera de quien la pagó')
      await expect(dialogo).toContainText('1.250,00')
      await page.keyboard.press('Escape')
      await expect(dialogo).toHaveCount(0)
      await autorizar.focus()
      await page.keyboard.press('Enter')
      await dialogo.getByRole('textbox', { name: 'Motivo' }).fill('Revisado contra el extracto')
      await sinDesborde(page)
      await page.screenshot(foto(`dialogo.${viewport.nombre}.${tema}`))
      await dialogo.getByRole('button', { name: 'Autorizar y devolver' }).focus()
      await page.keyboard.press('Enter')
      await expect(page.getByText('Devolución autorizada.')).toBeVisible()
      expect(enviados).toBe(1)
    })
  }
}
