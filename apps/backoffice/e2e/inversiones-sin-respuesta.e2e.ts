import { expect, test } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { afirmarRed, vigilarRed } from './apoyo/red'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * Condición 150 · «Inversiones sin respuesta» · **UI contra DOBLE** (`page.route`, datos SINTÉTICOS) del contrato REAL de
 * `inversiones.yaml` 1.4.0. No prueba el servicio corriendo.
 */
const ID = 'e1500000-0000-4000-8000-000000000001'
const OTRA = 'e1500000-0000-4000-8000-0000000000aa'
const LISTA = /\/inversiones\/ordenes-sin-respuesta(\?.*)?$/
const MOTIVO = 'El aliado respondió por nota escrita'
const orden = (n: number, mas: object = {}) => ({
  ordenId: ID.replace(/1$/, String(n)), titularId: OTRA, productoCodigo: 'DPF-180', tipoDeProducto: 'DPF', monto: { monto: '1000.00', moneda: 'BOB' }, estado: 'INCIERTA',
  creadaEn: '2026-12-24T10:00:00Z', horas: 30, consultas: 9, proximaConsulta: '2026-12-25T17:00:00Z', ultimoResultado: 'SIN_RESPUESTA', seCierraAMano: true, ...mas,
})
const cierre = (n: number, mas: object = {}) => ({ cierreId: ID.replace(/1$/, `9${n}`).slice(0, 36), ordenId: ID.replace(/1$/, String(n)), desenlace: 'NO_INVERTIDA', comprobante: 'NOTA-2026-77', motivo: MOTIVO, estado: 'SOLICITADA', solicitadaPor: OTRA, solicitadaEn: '2026-12-25T12:00:00Z', ...mas })
const FILAS = [
  orden(1),
  orden(2, { horas: 75, ultimoResultado: 'NO_COINCIDE', cierre: cierre(2) }),
  orden(3, { horas: 5, seCierraAMano: false, ultimoResultado: 'EN_TRAMITE' }),
  orden(4, { estado: 'POR_COBRAR', seCierraAMano: false, proximaConsulta: undefined }),
  orden(5, { estado: 'RECHAZADA', horas: 120, seCierraAMano: false, proximaConsulta: undefined, cierre: cierre(5, { estado: 'APLICADA', confirmadaTardeEn: '2026-12-25T15:00:00Z' }) }),
]

test('Tesorería pide el cierre con el comprobante: un solo pedido, y las faltas van en su campo', async ({ page }) => {
  const red = vigilarRed(page)
  const pedidos: unknown[] = []
  await page.route(LISTA, (r) => r.fulfill({ json: { ordenes: FILAS, total: FILAS.length } }))
  await page.route(new RegExp(`/inversiones/ordenes/${ID}/cierres$`), (r) => {
    pedidos.push(r.request().postDataJSON())
    return r.fulfill({ status: 201, json: cierre(1) })
  })
  await iniciarSesionDePrueba(page, ['TESORERIA_OPERAR'])
  await navegarSinRecargar(page, '/operacion/inversiones-sin-respuesta')
  await expect(page.getByRole('heading', { level: 1, name: 'Inversiones sin respuesta' })).toBeVisible()
  await expect(page.getByRole('button', { name: /^Cerrar, orden/ })).toHaveCount(1)
  await expect(page.getByRole('button', { name: /^Autorizar, orden/ })).toHaveCount(1)
  const abrir = page.getByRole('button', { name: `Cerrar, orden ${ID}` })

  await abrir.click()
  const dialogo = page.getByRole('dialog', { name: '¿Cerrar esta inversión?' })
  await expect(dialogo).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(dialogo).toBeHidden()
  await expect(abrir).toBeFocused()

  await abrir.click()
  await dialogo.getByRole('button', { name: 'Pedir cierre' }).click()
  await expect(dialogo.getByText('Elegí qué dice el aliado.')).toBeVisible()
  expect(pedidos).toEqual([])
  await dialogo.getByRole('radio', { name: /No se invirtió/ }).check({ force: true })
  await dialogo.getByRole('textbox', { name: 'Número del comprobante' }).fill('NOTA-2026-77')
  await dialogo.getByRole('textbox', { name: 'Qué pasó' }).fill(MOTIVO)
  await dialogo.getByRole('button', { name: 'Pedir cierre' }).click()
  await expect(page.getByRole('status').filter({ hasText: 'Quedó pedido' })).toBeVisible()
  expect(pedidos).toEqual([{ desenlace: 'NO_INVERTIDA', comprobante: 'NOTA-2026-77', motivo: MOTIVO }])
  await expect(page.locator('.resultado')).toBeFocused()
  await afirmarRed(red, [])
})

for (const viewport of Object.keys(VIEWPORTS) as Viewport[]) {
  for (const tema of TEMAS) {
    test(`captura ${viewport} ${tema}: lista, pedir, autorizar y vacía, sin desborde y con contraste`, async ({ page }) => {
      let filas: object[] = FILAS
      await page.route(LISTA, (r) => r.fulfill({ json: { ordenes: filas, total: filas.length } }))
      await iniciarSesionDePrueba(page, ['TESORERIA_OPERAR'])
      await navegarSinRecargar(page, '/operacion/inversiones-sin-respuesta')
      const autorizar = page.getByRole('button', { name: /^Autorizar, orden/ })
      await expect(autorizar).toBeVisible()
      await capturar(page, 'c150', 'lista', viewport, tema)
      await page.getByRole('button', { name: /^Cerrar, orden/ }).click()
      const pedir = page.getByRole('dialog', { name: '¿Cerrar esta inversión?' })
      await pedir.getByRole('radio', { name: /Sí se invirtió/ }).check({ force: true })
      await pedir.getByRole('button', { name: 'Pedir cierre' }).click()
      await expect(pedir.getByText('Falta este dato.').first()).toBeVisible()
      await capturar(page, 'c150', 'pedir', viewport, tema)
      await page.keyboard.press('Escape')
      await autorizar.click()
      await expect(page.getByRole('dialog', { name: '¿Autorizar el cierre?' })).toBeVisible()
      await capturar(page, 'c150', 'autorizar', viewport, tema)
      filas = []
      await page.keyboard.press('Escape')
      // Sin ese permiso vuelve al tablero: recién ahí la pantalla se desmontó y vuelve a pedir la lista.
      await navegarSinRecargar(page, '/operacion/entregas-detenidas')
      await expect(page).toHaveURL(/\/tablero/)
      await navegarSinRecargar(page, '/operacion/inversiones-sin-respuesta')
      await expect(page.getByText('No hay inversiones esperando respuesta.')).toBeVisible()
      await capturar(page, 'c150', 'vacia', viewport, tema)
    })
  }
}
