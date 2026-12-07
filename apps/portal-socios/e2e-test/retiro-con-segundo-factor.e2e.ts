import { expect, test, type BrowserContext, type Page } from '@playwright/test'
import { Vigia } from './apoyo/vigia'
import { codigoNuevo, iniciarSesion } from './apoyo/sesion'
import { irA } from './apoyo/portal'

/**
 * H2.S6.M6 contra el backend REAL de TEST, con SALDO CERO (regla 91: no se inventan asientos ni se mueve dinero).
 * Lo que el contrato permite sin saldo, y esta prueba ejercita: (1) la pantalla Retirar dice, antes de pedir nada,
 * por qué no se puede retirar y qué hacer; (2) el servidor exige el segundo factor, rechaza un retiro sin evidencia o
 * con evidencia falsa, y con evidencia verdadera pero sin saldo contesta un error accionable (código + mensaje), sin
 * 5xx, y un reintento con la misma `Idempotency-Key` no retira nada. Todos los pedidos usan un importe que ningún
 * saldo de TEST cubre: si el servidor llegara a aceptarlo, la prueba falla (y eso sería un defecto de producto).
 * NO cubre: el botón bloqueado mientras viaja un retiro real (exige saldo liberado y cuenta verificada: lo cubren el
 * vitest y el E2E del simulado); ver REPORTE.md, «No cubierto».
 */
test.describe.configure({ mode: 'serial' })

const IMPORTE = '1000000.00'
let contexto: BrowserContext
let page: Page
let vigia: Vigia
let token = ''
let socioId = ''

test.beforeAll(async ({ browser }) => {
  contexto = await browser.newContext({ baseURL: 'http://127.0.0.1:4401', locale: 'es-BO', timezoneId: 'America/La_Paz', viewport: { width: 1280, height: 800 }, colorScheme: 'light' })
  page = await contexto.newPage()
  vigia = new Vigia(page)
  token = await iniciarSesion(page, vigia)
  const misSocios = await page.request.get('/api/v1/socios/mios', { headers: { Authorization: `Bearer ${token}` } })
  expect(misSocios.status(), 'GET /socios/mios con la sesión de la cuenta sintética').toBe(200)
  const lista = (await misSocios.json()) as { items: { socioId: string }[] }
  expect(lista.items.length, 'la cuenta sintética representa al menos un socio (seed 22)').toBeGreaterThan(0)
  socioId = lista.items[0]!.socioId
})
test.afterAll(async () => {
  await contexto?.close()
})

const cabeceras = (clave?: string) => ({ Authorization: `Bearer ${token}`, ...(clave ? { 'Idempotency-Key': clave } : {}) })
const MOTIVOS = /no están habilitados|Todavía no hay una cuenta bancaria|está verificando la cuenta|cambió hace poco|No tenés saldo disponible|Todavía no hay billetera/

/** Un error accionable del contrato: 4xx con `codigo` y `mensaje` de texto, y NUNCA datos del servidor crudos. */
async function esperarRechazo(r: { status(): number; json(): Promise<unknown> }, que: string): Promise<{ codigo: string }> {
  expect(r.status(), `${que}: tiene que ser un rechazo 4xx (ni éxito ni 5xx)`).toBeGreaterThanOrEqual(400)
  expect(r.status(), `${que}: un 5xx es un defecto`).toBeLessThan(500)
  const cuerpo = (await r.json()) as { codigo?: unknown; mensaje?: unknown }
  expect(typeof cuerpo.codigo, `${que}: el error trae su código`).toBe('string')
  expect(typeof cuerpo.mensaje === 'string' && cuerpo.mensaje.length > 0, `${que}: el error trae un mensaje`).toBe(true)
  return { codigo: cuerpo.codigo as string }
}

test.describe('portal del socio · backend REAL de TEST · retiro con segundo factor (saldo cero)', () => {
  test('la pantalla Retirar resuelve su estado y, si no se puede retirar, lo dice con qué hacer; con monto fuera del disponible, el error va al campo', async () => {
    await vigia.permitiendo([404], async () => {
      await irA(page, 'Retirar', 'Retirar')
      const bloqueo = page.getByText(MOTIVOS)
      const formulario = page.getByLabel('Monto a retirar')
      await expect(bloqueo.or(formulario).first()).toBeVisible()
      if (await formulario.isVisible()) {
        // Hay saldo y cuenta verificada en TEST: se comprueba solo el rechazo por monto, sin confirmar ningún retiro.
        await formulario.fill('999999999,00')
        await page.getByRole('button', { name: 'Continuar' }).click()
        await expect(formulario).toHaveAttribute('aria-invalid', 'true')
      }
    })
    vigia.cerrar()
  })

  test('el servidor exige segundo factor: sin evidencia o con evidencia falsa, el retiro se rechaza con un error accionable', async () => {
    const url = `/api/v1/billeteras-de-socio/${socioId}/retiros`
    const monto = { monto: IMPORTE, moneda: 'BOB' }
    const sinEvidencia = await page.request.post(url, { headers: cabeceras(crypto.randomUUID()), data: { monto } })
    await esperarRechazo(sinEvidencia, 'retiro sin evidencia de segundo factor')
    const falsa = await page.request.post(url, { headers: cabeceras(crypto.randomUUID()), data: { monto, evidenciaMfa: 'evidencia.que.no.existe' } })
    await esperarRechazo(falsa, 'retiro con evidencia falsa')
  })

  test('step-up real: el desafío atado al monto pide el código, la evidencia llega, y sin saldo el retiro se rechaza; reintentar con la misma clave no retira nada', async () => {
    const desafio = await page.request.post('/api/v1/sesiones/desafios', { headers: cabeceras(crypto.randomUUID()), data: { proposito: 'RETIRO', monto: IMPORTE, moneda: 'BOB' } })
    expect([200, 201], 'abrir el desafío de segundo factor para el retiro').toContain(desafio.status())
    const { desafioId } = (await desafio.json()) as { desafioId: string }
    expect(typeof desafioId).toBe('string')

    const verificacion = await page.request.post(`/api/v1/sesiones/desafios/${desafioId}/verificacion`, { headers: cabeceras(), data: { factor: { tipo: 'TOTP', valor: await codigoNuevo() } } })
    expect(verificacion.status(), 'verificar el código TOTP del desafío').toBe(200)
    const { evidencia } = (await verificacion.json()) as { evidencia: string }
    expect(typeof evidencia).toBe('string')

    const clave = crypto.randomUUID()
    const pedido = { headers: cabeceras(clave), data: { monto: { monto: IMPORTE, moneda: 'BOB' }, evidenciaMfa: evidencia } }
    const primero = await page.request.post(`/api/v1/billeteras-de-socio/${socioId}/retiros`, pedido)
    const rechazo = await esperarRechazo(primero, 'retiro por un importe que ningún saldo cubre')
    const repetido = await page.request.post(`/api/v1/billeteras-de-socio/${socioId}/retiros`, pedido)
    expect(repetido.status(), 'el reintento con la misma Idempotency-Key tampoco retira').toBeGreaterThanOrEqual(400)
    expect(repetido.status()).toBeLessThan(500)
    test.info().annotations.push({ type: 'rechazo del retiro sin saldo', description: `HTTP ${primero.status()} ${rechazo.codigo}` })
  })
})
