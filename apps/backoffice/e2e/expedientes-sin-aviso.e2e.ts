import { expect, test } from '@playwright/test'
import { afirmarRed, vigilarRed } from './apoyo/red'
import { iniciarSesionDePrueba } from './apoyo/sesion-e2e'

/**
 * R-GAR-21 · «Avisar de nuevo» · **UI contra DOBLE** (`page.route`, datos SINTÉTICOS) del contrato REAL de `garantia.yaml`
 * 5.1.0 (`listarExpedientesSinAviso`, `avisarDeNuevo`). No prueba el servicio corriendo.
 */
const ID = 'e4000000-0000-4000-8000-000000000001'
const CAPTURAS = '../../docs/trabajo/2026-12-25-e4-descargo-por-mora/evidencia/capturas/backoffice'
const filas = [
  { expedienteId: ID, codigoExpediente: 'EXP-SINT-0001', avisoQueFalta: 'DESCARGO_HABILITADO', desde: '2026-12-01T10:00:00Z', habriaVencidoEl: '2026-12-06T10:00:00Z', restringida: true, frenadoDesde: null, frenadoPor: null, vecesFrenado: 0 },
  { expedienteId: ID.replace(/1$/, '2'), codigoExpediente: 'EXP-SINT-0002', avisoQueFalta: 'DESCARGO_RESUELTO', desde: '2026-12-03T10:00:00Z', habriaVencidoEl: '2026-12-08T10:00:00Z', restringida: false, frenadoDesde: null, frenadoPor: null, vecesFrenado: 0 },
  { expedienteId: ID.replace(/1$/, '3'), codigoExpediente: 'EXP-SINT-0003', avisoQueFalta: 'DESCARGO_HABILITADO', desde: '2026-12-04T10:00:00Z', habriaVencidoEl: '2026-12-09T10:00:00Z', restringida: false, frenadoDesde: '2026-12-10T15:00:00Z', frenadoPor: 'SIN_ACCESO', vecesFrenado: 2 },
]

test('Riesgos pide avisar de nuevo: confirma, sale un solo pedido y queda dicho', async ({ page }) => {
  const red = vigilarRed(page)
  let pedidos = 0
  await page.route(/\/incumplimientos\/sin-aviso(\?.*)?$/, (r) => r.fulfill({ json: { items: filas, pagina: 1, limite: 25, total: 3 } }))
  await page.route(new RegExp(`/incumplimientos/${ID}/aviso$`), (r) => {
    pedidos++
    return r.fulfill({ json: { expedienteId: ID, pedido: true } })
  })
  await iniciarSesionDePrueba(page, ['ver:cumplimiento', 'INCUMPLIMIENTO_RESOLVER'], 'OFICIAL_CUMPLIMIENTO')
  await page.evaluate(() => {
    history.pushState({}, '', '/cumplimiento/descargos/sin-aviso')
    window.dispatchEvent(new PopStateEvent('popstate'))
  })
  await expect(page.getByRole('heading', { level: 1, name: 'Expedientes sin aviso' })).toBeVisible()
  await expect(page.getByText('EXP-SINT-0002')).toBeVisible()
  await expect(page.getByText('Plazo frenado', { exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Avisar de nuevo, expediente EXP-SINT-0003' })).toHaveCount(0)
  for (const v of [{ n: '390', w: 390, h: 844 }, { n: '768', w: 768, h: 1024 }, { n: '1440', w: 1440, h: 900 }]) {
    for (const tema of ['light', 'dark'] as const) {
      await page.setViewportSize({ width: v.w, height: v.h })
      await page.emulateMedia({ colorScheme: tema })
      await page.screenshot({ path: `${CAPTURAS}/sin-aviso-${v.n}-${tema}.png`, animations: 'disabled' })
    }
  }
  await page.emulateMedia({ colorScheme: 'light' })
  const abrir = page.getByRole('button', { name: 'Avisar de nuevo, expediente EXP-SINT-0001' })
  await abrir.click()
  const dialogo = page.getByRole('dialog', { name: '¿Avisar de nuevo a la persona?' })
  await expect(dialogo).toBeVisible()
  await page.screenshot({ path: `${CAPTURAS}/confirmar-1440-light.png`, animations: 'disabled' })
  await page.keyboard.press('Escape')
  await expect(dialogo).toBeHidden()
  await expect(abrir).toBeFocused()
  expect(pedidos).toBe(0)
  await abrir.click()
  await dialogo.getByRole('button', { name: 'Avisar de nuevo' }).click()
  await expect(page.getByRole('status').filter({ hasText: 'Se pidió avisar de nuevo por el expediente EXP-SINT-0001' })).toBeVisible()
  expect(pedidos).toBe(1)
  await expect(abrir).toBeFocused()

  // Otra persona ya lo resolvió: la fila se va y el foco queda en lo que se dijo, no perdido en la página.
  await page.route(new RegExp(`/incumplimientos/${ID}/aviso$`), (r) => r.fulfill({ status: 422, json: { codigo: 'AP-CU25-14', mensaje: 'x', trazaId: 't' } }))
  await page.route(/\/incumplimientos\/sin-aviso(\?.*)?$/, (r) => r.fulfill({ json: { items: [filas[1]], pagina: 1, limite: 25, total: 1 } }))
  await abrir.click()
  await dialogo.getByRole('button', { name: 'Avisar de nuevo' }).click()
  await expect(page.getByRole('alert').filter({ hasText: 'ya no le falta ningún aviso' })).toBeVisible()
  await expect(abrir).toBeHidden()
  await expect(page.locator('.resultado')).toBeFocused()
  await afirmarRed(red, [{ estado: 422, metodo: 'POST', ruta: new RegExp(`/incumplimientos/${ID}/aviso$`), codigo: 'AP-CU25-14', motivo: 'doble: otra persona ya lo resolvió (nivel límite, regla 65)' }])
})
