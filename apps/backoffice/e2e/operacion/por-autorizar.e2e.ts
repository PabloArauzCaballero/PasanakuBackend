import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'

/**
 * CU-14, CU-19 y CU-33 · devoluciones por autorizar. **BACKEND SIMULADO, DECLARADO** (regla 80.3.10): datos sintéticos con la forma
 * de los contratos. Los servicios reales los prueban CU14ReversosPendientesTest, CU19PendientesTest y CU33PendientesTest.
 */
const ID = (n: number) => `00000000-0000-4000-8000-0000000000${String(n).padStart(2, '0')}`
const DIR = '../../.playwright/backoffice/visual/por-autorizar'
const base = { solicitadaPor: ID(30), solicitadaEn: '2026-12-21T15:00:00Z', moneda: 'BOB' }
const asiento = [
  { cuentaCodigo: '2.1.01.003', cuentaNombre: 'Saldo de grupos en custodia', debe: '1250.00', haber: '0.00' },
  { cuentaCodigo: '2.1.01.001', cuentaNombre: 'Saldo de personas en custodia', debe: '0.00', haber: '1250.00' },
]
const reverso = (n: number, p: object) => ({ ...base, solicitudId: ID(n), transaccionOriginalId: ID(n + 40), tipoDeTransaccion: 'APORTE_A_GRUPO', ocurridaEn: base.solicitadaEn, tipo: 'ERROR_OPERATIVO', motivo: 'Se cobró dos veces la misma cuota de diciembre por un corte.', monto: '1250.00', yaDevuelto: '0.00', queda: '1250.00', dejaRestitucion: false, contraAsiento: asiento, ...p })
const DATOS: Record<string, object[]> = {
  '/billetera/reversos/pendientes': [reverso(1, {}), reverso(2, { impedimento: 'LA_PEDISTE', monto: '80.00' }), reverso(3, { dejaRestitucion: true, contraAsiento: [], monto: '35.50' })],
  '/comisiones/devoluciones/pendientes': [{ ...base, devolucionId: ID(11), devengoId: ID(51), motivo: 'RECLAMO_PROCEDENTE', detalle: 'El reclamo salió a favor de la persona.', forma: 'ABONO_BILLETERA', monto: '10.00', cobrado: '18.00', yaDevuelto: '10.00', queda: '8.00', impedimento: 'NO_QUEDA', reclamoId: ID(70) }],
  '/pagos/reembolsos/pendientes': [{ reembolsoId: ID(21), pagoId: ID(61), motivo: 'DUPLICADO', solicitadoPor: ID(30), solicitadoEn: base.solicitadaEn, moneda: 'BOB', monto: '40.00', montoDelPago: '100.00', otrosReembolsos: '35.00', queda: '25.00' }],
}

async function doble(page: Page, datos: Record<string, object[] | null>): Promise<string[]> {
  const escritos: string[] = []
  // La fecha límite del reclamo del que nació una comisión: falta poco, así que alarma.
  await page.route(/\/api\/v1\/reclamos\/limites/, (route) => route.fulfill({ json: [{ reclamoId: ID(70), limiteVigente: '2099-01-10T23:00:00Z', abierto: true, porVencer: true }] }))
  await page.route(/\/api\/v1\/(billetera\/reversos|comisiones\/devoluciones|pagos\/reembolsos)\//, async (route) => {
    const ruta = new URL(route.request().url()).pathname.replace(/^.*\/api\/v1/, '')
    if (route.request().method() === 'POST') {
      escritos.push(`${ruta} ${route.request().headers()['idempotency-key'] ? 'con clave' : 'sin clave'}`)
      return route.fulfill({ status: 201, contentType: 'application/json', body: '{}' })
    }
    const items = datos[ruta]
    return items ? route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ items }) }) : route.fulfill({ status: 503, contentType: 'application/json', body: '{"codigo":"AP-SISTEMA-01","mensaje":"x","trazaId":"traza-e2e"}' })
  })
  return escritos
}

test('autorizar con teclado: confirma, sale un solo pedido y vuelve a la lista sin ese', async ({ page }) => {
  const escritos = await doble(page, DATOS)
  await iniciarSesionDePrueba(page, ['REVERSO_AUTORIZAR'], 'RIESGOS')
  await navegarSinRecargar(page, '/operacion/por-autorizar')
  const tarjetas = page.locator('ap-tarjeta-de-pendiente')
  await expect(tarjetas).toHaveCount(5)
  await expect(tarjetas.filter({ hasText: 'Nació de un reclamo sin contestar' })).toContainText('Por vencer')
  const boton = tarjetas.first().getByRole('button', { name: 'Autorizar' })
  await boton.focus()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('dialog')).toContainText('Vas a autorizar Bs 1.250,00')
  await page.keyboard.press('Escape')
  await expect(page.getByRole('dialog')).toBeHidden()
  await expect(boton).toBeFocused()
  expect(escritos).toEqual([])
  await boton.click()
  await page.getByRole('dialog').getByRole('button', { name: 'Autorizar' }).click()
  await expect(page.getByText('Listo: quedó autorizado.')).toBeVisible()
  await expect(tarjetas).toHaveCount(4)
  expect(escritos).toEqual([`/billetera/reversos/${ID(1)}/autorizacion con clave`])
})

test('rechazar una comisión y un reembolso: pide el motivo y sale un pedido por cada uno', async ({ page }) => {
  const escritos = await doble(page, DATOS)
  await iniciarSesionDePrueba(page, ['REVERSO_AUTORIZAR'], 'RIESGOS')
  await navegarSinRecargar(page, '/operacion/por-autorizar')
  const tarjetas = page.locator('ap-tarjeta-de-pendiente')
  await expect(tarjetas).toHaveCount(5)
  for (const [n, quedan] of [[4, 4], [3, 3]] as const) {
    await tarjetas.nth(n).getByRole('button', { name: 'Rechazar' }).click()
    const dialogo = page.getByRole('dialog')
    await dialogo.getByLabel('Por qué la rechazás').fill('El importe estaba bien cobrado, no corresponde.')
    await dialogo.getByRole('button', { name: 'Rechazar' }).click()
    await expect(tarjetas).toHaveCount(quedan)
    await expect(page.locator(':focus')).toHaveText('Listo: quedó rechazado.')
  }
  expect(escritos).toEqual([`/pagos/reembolsos/${ID(21)}/rechazo con clave`, `/comisiones/devoluciones/${ID(11)}/rechazo con clave`])
})

test('al resolver lo último de la página trae la siguiente y el foco queda en el resultado', async ({ page }) => {
  await page.route(/\/pendientes/, (route) => {
    const url = new URL(route.request().url())
    if (!url.pathname.includes('/reversos/')) return route.fulfill({ json: { items: [] } })
    pedidas += 1
    return route.fulfill({ json: pedidas === 1 ? { items: [reverso(1, {})], proximoDespuesDe: base.solicitadaEn, proximoDespuesDeId: ID(1) } : { items: [reverso(2, {})] } })
  })
  let pedidas = 0
  await page.route(/\/autorizacion$/, (route) => route.fulfill({ status: 201, json: {} }))
  await iniciarSesionDePrueba(page, ['REVERSO_AUTORIZAR'], 'RIESGOS')
  await navegarSinRecargar(page, '/operacion/por-autorizar')
  await page.locator('ap-tarjeta-de-pendiente').getByRole('button', { name: 'Autorizar' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Autorizar' }).click()
  await expect.poll(() => pedidas).toBe(2)
  await expect(page.locator('ap-tarjeta-de-pendiente')).toHaveCount(1)
  await expect(page.locator(':focus')).toHaveText('Listo: quedó autorizado.')
})

test('sin REVERSO_AUTORIZAR no hay pantalla ni entrada en el menú, y no se pide nada', async ({ page }) => {
  await doble(page, DATOS)
  const pedidos: string[] = []
  page.on('request', (r) => { if (/pendientes/.test(r.url())) pedidos.push(r.url()) })
  await iniciarSesionDePrueba(page, ['AUDITORIA_LEER'], 'AUDITOR')
  await navegarSinRecargar(page, '/operacion/por-autorizar')
  await expect(page.getByRole('heading', { name: 'Devoluciones por autorizar' })).toHaveCount(0)
  expect(pedidos).toEqual([])
})

for (const v of [{ nombre: 'movil', width: 360, height: 800 }, { nombre: 'tablet', width: 768, height: 1024 }, { nombre: 'escritorio', width: 1440, height: 900 }] as const) {
  for (const tema of ['light', 'dark'] as const) {
    test(`por autorizar visual — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errores.push(m.text()) })
      const foto = async (nombre: string) => {
        expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), `${nombre}: no se desborda`).toBeLessThanOrEqual(0)
        await page.evaluate(() => window.scrollTo(0, 0))
        await page.screenshot({ path: `${DIR}/${nombre}.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      }
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
      const datos: Record<string, object[] | null> = { ...DATOS }
      await doble(page, datos)
      await iniciarSesionDePrueba(page, ['REVERSO_AUTORIZAR', 'AUDITORIA_LEER'], 'RIESGOS')
      await navegarSinRecargar(page, '/operacion/por-autorizar')
      await expect(page.locator('ap-tarjeta-de-pendiente')).toHaveCount(5)
      await page.getByText('Ver el asiento que se va a registrar').first().click()
      await expect(page.getByText('Saldo de grupos en custodia').first()).toBeVisible()
      await foto('1-lista')
      await page.getByRole('button', { name: 'Rechazar', exact: true }).first().click()
      await expect(page.getByRole('dialog')).toBeVisible()
      await foto('2-rechazo')
      await page.keyboard.press('Escape')
      datos['/billetera/reversos/pendientes'] = []
      datos['/comisiones/devoluciones/pendientes'] = null
      await navegarSinRecargar(page, '/operacion/reversos')
      await expect(page.locator('ap-listado-de-reversos')).toBeVisible()
      await navegarSinRecargar(page, '/operacion/por-autorizar')
      await expect(page.getByText('No hay reversos esperando.')).toBeVisible()
      await expect(page.getByText('No pudimos cargar las comisiones.')).toBeVisible()
      await foto('3-vacio-y-error')
      expect(errores).toEqual([])
    })
  }
}
