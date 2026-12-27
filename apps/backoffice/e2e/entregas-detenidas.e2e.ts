import { expect, test } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { afirmarRed, vigilarRed } from './apoyo/red'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * Condición 181 · «Entregas detenidas» · **UI contra DOBLE** (`page.route`, datos SINTÉTICOS) del contrato REAL de
 * `entregas.yaml` 6.2.0. No prueba el servicio corriendo.
 */
const ID = 'e1810000-0000-4000-8000-000000000001'
const GRUPO = 'e1810000-0000-4000-8000-000000000099'
const OTRA = 'e1810000-0000-4000-8000-0000000000aa'
const LISTA = /\/entregas\/automaticas\/detenidas(\?.*)?$/
const fallida = { periodoId: ID, grupoId: GRUPO, situacion: 'FALLIDA', motivo: 'AP-CU22-07', intentos: 0, desde: '2026-12-24T10:00:00Z' }
const pedida = { ...fallida, periodoId: ID.replace(/1$/, '2'), motivo: 'AP-CU22-17', retomaPedidaPor: OTRA, retomaPedidaEn: '2026-12-25T10:00:00Z', motivoDeLaRetoma: 'Aportes corrigió el grupo del período' }
const atascada = { ...fallida, periodoId: ID.replace(/1$/, '3'), situacion: 'ATASCADA', motivo: 'AP-CU22-06', intentos: 7, proximoIntentoEn: '2026-12-25T18:00:00Z' }

test('Tesorería pide volver a intentar: con motivo, un solo pedido, y no puede confirmar la de otra', async ({ page }) => {
  const red = vigilarRed(page)
  const pedidos: unknown[] = []
  let filas: object[] = [fallida, pedida, atascada]
  await page.route(LISTA, (r) => r.fulfill({ json: { items: filas } }))
  await page.route(new RegExp(`/entregas/automaticas/${ID}/retoma$`), (r) => {
    pedidos.push(r.request().postDataJSON())
    filas = [{ ...fallida, retomaPedidaPor: OTRA, retomaPedidaEn: '2026-12-25T12:00:00Z', motivoDeLaRetoma: 'Se corrigió el grupo' }, pedida, atascada]
    return r.fulfill({ json: { periodoId: ID, estado: 'PEDIDA' } })
  })
  await iniciarSesionDePrueba(page, ['ENTREGA_EJECUTAR'])
  await navegarSinRecargar(page, '/operacion/entregas-detenidas')
  await expect(page.getByRole('heading', { level: 1, name: 'Entregas detenidas' })).toBeVisible()
  await expect(page.getByRole('button', { name: /^Confirmar, período/ })).toHaveCount(0)
  const abrir = page.getByRole('button', { name: `Volver a intentar, período ${ID}` })
  await expect(page.getByRole('button', { name: /^Volver a intentar, período/ })).toHaveCount(1)

  await abrir.click()
  const dialogo = page.getByRole('dialog', { name: '¿Volver a intentar esta entrega?' })
  await expect(dialogo).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(dialogo).toBeHidden()
  await expect(abrir).toBeFocused()

  await abrir.click()
  await dialogo.getByRole('button', { name: 'Pedir' }).click()
  await expect(dialogo.getByText('en al menos 10 letras')).toBeVisible()
  expect(pedidos).toEqual([])
  await dialogo.getByRole('textbox', { name: 'Qué se corrigió' }).fill('Se corrigió el grupo del período')
  await dialogo.getByRole('button', { name: 'Pedir' }).click()
  await expect(page.getByRole('status').filter({ hasText: 'Quedó pedido' })).toBeVisible()
  expect(pedidos).toEqual([{ motivo: 'Se corrigió el grupo del período' }])
  await expect(abrir).toBeHidden()
  await expect(page.locator('.resultado')).toBeFocused()
  await afirmarRed(red, [])
})

for (const viewport of Object.keys(VIEWPORTS) as Viewport[]) {
  for (const tema of TEMAS) {
    test(`captura ${viewport} ${tema}: lista, confirmar y vacía, sin desborde y con contraste`, async ({ page }) => {
      let filas: object[] = [fallida, pedida, atascada]
      await page.route(LISTA, (r) => r.fulfill({ json: { items: filas } }))
      await iniciarSesionDePrueba(page, ['ENTREGA_AUTORIZAR'])
      await navegarSinRecargar(page, '/operacion/entregas-detenidas')
      const confirmar = page.getByRole('button', { name: /^Confirmar, período/ })
      await expect(confirmar).toBeVisible()
      await capturar(page, 'c181', 'detenidas', viewport, tema)
      await confirmar.click()
      await expect(page.getByRole('dialog', { name: '¿Confirmar que se vuelva a intentar?' })).toBeVisible()
      await capturar(page, 'c181', 'confirmar', viewport, tema)
      filas = []
      await page.keyboard.press('Escape')
      await navegarSinRecargar(page, '/operacion/entregas')
      await expect(page.getByRole('heading', { level: 1, name: 'Entregas', exact: true })).toBeVisible()
      await navegarSinRecargar(page, '/operacion/entregas-detenidas')
      await expect(page.getByText('No hay entregas detenidas.')).toBeVisible()
      await capturar(page, 'c181', 'vacia', viewport, tema)
    })
  }
}
