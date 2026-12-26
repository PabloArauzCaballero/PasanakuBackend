import { expect, test, type Page } from '@playwright/test'
import { capturar, todas } from './apoyo/capturas-f2'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'
import { COMPARTIDO, PROPIO, servirTableros } from './apoyo/tableros-propios-sinteticos'
import { FINANCIERO, servir } from './apoyo/tableros-sinteticos'

/**
 * CU-240 y CU-241 · recorrido y prueba visual de los tableros propios. **Las respuestas son un DOBLE declarado**: prueba la pantalla,
 * no la integración con `auditoria`.
 */
const P = 'h19'

async function abrir(page: Page, ruta: string, ...permisos: string[]) {
  await servir(page, '/indicadores', { cuerpo: FINANCIERO })
  await iniciarSesionDePrueba(page, ['TABLERO_FINANCIERO_VER', ...permisos])
  await navegarSinRecargar(page, ruta)
}

test('armar uno nuevo solo con el teclado, y verlo en el orden elegido', async ({ page }) => {
  await servirTableros(page, [])
  await abrir(page, '/tablero/mios')
  await expect(page.getByText('Todavía no armaste ningún tablero')).toBeVisible()
  await todas(page, P, 'mios-vacio')

  const boton = (nombre: string) => page.getByRole('button', { name: nombre, exact: true })
  const pulsar = async (nombre: string) => {
    await boton(nombre).focus()
    await page.keyboard.press('Enter')
  }
  /** La pantalla lleva el foco al «Agregar» que sigue y, tras el último, al título. Hay que verlo llegar: si no, el Enter cae ahí. */
  const agregar = async (nombre: string, siguiente?: string) => {
    await pulsar(`Agregar ${nombre}`)
    await expect(siguiente ? boton(`Agregar ${siguiente}`) : page.getByRole('heading', { name: 'Indicadores que podés agregar' })).toBeFocused()
  }
  await pulsar('Armar un tablero')
  await expect(page.getByRole('heading', { level: 1, name: 'Armar un tablero' })).toBeVisible()
  await agregar('Saldo cargado', 'Aportes cobrados')
  await agregar('Tasa de mora')
  await agregar('Comisiones cobradas')
  await pulsar('Subir Comisiones cobradas')
  await expect(page.getByRole('status').filter({ hasText: 'Comisiones cobradas: lugar 2 de 3' })).toBeAttached()
  await expect(boton('Subir Comisiones cobradas')).toBeFocused()
  await todas(page, P, 'armador')
  await pulsar('Guardar el tablero')
  await expect(page.getByText('Ponele un nombre al tablero.')).toBeVisible()
  await capturar(page, P, 'armador-falta', 'movil', 'light')
  await page.getByLabel('Nombre del tablero').focus()
  await page.keyboard.type('Mis lunes')
  await pulsar('Guardar el tablero')

  await expect(page.getByRole('heading', { level: 1, name: 'Mis lunes' })).toBeVisible()
  // «Saldo cargado» trae una tarjeta por moneda.
  await expect(page.locator('[data-indicador]')).toHaveCount(4)
  const orden = await page.locator('[data-indicador]').evaluateAll((els) => els.map((e) => e.getAttribute('data-indicador')))
  expect([...new Set(orden)]).toEqual(['SALDO_CARGADO', 'COMISIONES_COBRADAS', 'TASA_MORA'])
})

test('verlo con cada gráfico, y lo que no puede ver en su lugar y sin número', async ({ page }) => {
  await servirTableros(page, [PROPIO, COMPARTIDO])
  await abrir(page, '/tablero/mios', 'TABLERO_COMPARTIR')
  await expect(page.getByRole('link', { name: 'Caja del área' })).toBeVisible()
  await todas(page, P, 'mios-datos')
  await page.getByRole('link', { name: PROPIO.nombre }).click()

  const tarjeta = (codigo: string) => page.locator(`[data-indicador="${codigo}"]`)
  await expect(tarjeta('SALDO_CARGADO').locator('polyline').first()).toBeVisible()
  await expect(tarjeta('COMISIONES_COBRADAS').locator('rect').first()).toBeVisible()
  await expect(tarjeta('RETIROS_PENDIENTES').getByRole('slider')).toHaveCount(0)
  await expect(tarjeta('USUARIOS_NUEVOS').getByText('No lo podés ver')).toBeVisible()
  await todas(page, P, 'ver')
})

test('compartir dice antes qué no ve cada área; uno ajeno se copia pero no se cambia', async ({ page }) => {
  await servirTableros(page, [{ ...PROPIO, tarjetas: [...PROPIO.tarjetas.slice(0, 3), { codigo: 'GRUPOS_NUEVOS', forma: 'LINEA', sinPermiso: false }] }, COMPARTIDO])
  await abrir(page, `/tablero/mios/${PROPIO.id}`, 'TABLERO_COMPARTIR')
  await page.getByRole('button', { name: 'Compartir', exact: true }).click()
  await expect(page.getByRole('checkbox', { name: 'Área comercial' })).toBeDisabled()
  await expect(page.getByText(/No ve: Saldo cargado, Comisiones cobradas/).first()).toBeVisible()
  await todas(page, P, 'compartir')
  // A la que no ve todo se le puede hacer una copia sin esas tarjetas.
  await page.getByRole('button', { name: 'Hacer una copia sin estas tarjetas para Área comercial' }).click()
  await expect(page.getByRole('heading', { level: 1, name: `${PROPIO.nombre} · Área comercial` })).toBeVisible()
  await expect(page.locator('[data-indicador]')).toHaveCount(1)
  await navegarSinRecargar(page, `/tablero/mios/${PROPIO.id}`)
  await page.getByRole('button', { name: 'Compartir', exact: true }).click()
  await page.getByText('Área financiera', { exact: true }).click()
  await page.getByRole('button', { name: 'Guardar', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Compartir el tablero' })).toBeHidden()

  await navegarSinRecargar(page, `/tablero/mios/${COMPARTIDO.id}`)
  await expect(page.getByRole('heading', { level: 1, name: COMPARTIDO.nombre })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Cambiar', exact: true })).toHaveCount(0)
  await capturar(page, P, 'de-otra', 'movil', 'dark')
  await capturar(page, P, 'de-otra', 'escritorio', 'light')
  await page.getByRole('button', { name: 'Hacer una copia' }).click()
  await expect(page.getByLabel('Nombre del tablero')).toHaveValue(`Copia de ${COMPARTIDO.nombre}`)
})

test('error y cargando: ofrece volver a intentar sin mostrar el detalle interno', async ({ page }) => {
  await servirTableros(page, [], { estado: 500 })
  await abrir(page, '/tablero/mios')
  await expect(page.getByRole('button', { name: 'Volver a intentar' }).first()).toBeVisible()
  await expect(page.getByText('detalle interno')).toHaveCount(0)
  await capturar(page, P, 'mios-error', 'movil', 'light')
  await capturar(page, P, 'mios-error', 'escritorio', 'dark')
  await servirTableros(page, [], { colgar: true })
  await page.getByRole('button', { name: 'Volver a intentar' }).first().click()
  await navegarSinRecargar(page, '/tablero/mios/nuevo')
  await expect(page.locator('[role=status][aria-label="Buscando los indicadores"]')).toBeVisible()
  await capturar(page, P, 'armador-cargando', 'movil', 'dark')
  await capturar(page, P, 'armador-cargando', 'escritorio', 'light')
})
