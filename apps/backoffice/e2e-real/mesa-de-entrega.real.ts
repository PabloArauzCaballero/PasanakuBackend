import { expect, test, type Browser, type Page } from '@playwright/test'
import { capturar3x2, ingresar, ir, operador, vigilar, type Operador } from './apoyo'

/**
 * EJEC-4 · mesa de entrega (CU-22 + CU-28) contra `identidad` + `entregas` + `aportes` REALES y Postgres local (sin
 * gateway: proxy por prefijo, declarado en el reporte). Datos: semillas de dev (sintéticas) y dos operadores sintéticos
 * con TOTP real: Tesorería (`OP_TES_*`, ENTREGA_EJECUTAR) y Riesgos (`OP_RIE_*`, ENTREGA_AUTORIZAR). Los identificadores
 * llegan por entorno (`MESA_*`); el plan del trabajo dice de dónde salen. Recorrido: fondeo que el servidor rechaza →
 * fondeo idempotente → orden sin autorizar (rechazo real) → autorización por OTRA persona → orden a cuenta inexistente
 * (rechazo real) → orden emitida → orden repetida sin duplicar.
 */
const E = (n: string) => process.env[n] ?? ''
const CAPTURAS = '../../docs/trabajo/2026-12-01-ejec4-portal-ciclo/evidencia/capturas'
const capturar = (page: Page, nombre: string) => capturar3x2(page, CAPTURAS, nombre)

async function sesion(browser: Browser, op: Operador) {
  const ctx = await browser.newContext({ baseURL: 'http://127.0.0.1:4300', viewport: { width: 1280, height: 900 } })
  const page = await ctx.newPage()
  const red = vigilar(page)
  await ingresar(page, op)
  return { ctx, page, red }
}

async function emitir(page: Page, entrega: string, cuenta: string): Promise<void> {
  await ir(page, `/operacion/entregas?paso=emitir&entrega=${entrega}`)
  await expect(page.getByRole('heading', { name: 'Emitir la orden de desembolso' })).toBeVisible()
  await page.getByLabel('Proveedor de pagos').fill(E('MESA_PROVEEDOR'))
  await page.getByLabel('Cuenta de destino verificada').fill(cuenta)
  await page.getByLabel('Glosa').fill('Entrega del turno (ensayo local)')
  await page.getByRole('checkbox', { name: /saldo de esta entrega está retenido/ }).check()
  await page.getByRole('button', { name: 'Revisar y emitir' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Emitir la orden' }).click()
}

test('A · fondeo rechazado e idempotente, orden sin autorizar, autorización por otra persona, cuenta inválida', async ({ browser }) => {
  const tes = await sesion(browser, operador('OP_TES'))
  const p = tes.page
  await ir(p, '/operacion/entregas')
  await expect(p.getByRole('heading', { name: 'Fondear el pozo del turno' })).toBeVisible()
  await expect(p.getByText('No hay un paso de «ejecutar»')).toBeVisible()
  await capturar(p, '01-mesa-inicial')

  // Inválido en el cliente: nada sale y cada error queda en su campo.
  await p.getByRole('button', { name: 'Revisar y fondear' }).click()
  await expect(p.getByText('Ese identificador no tiene el formato 8-4-4-4-12.').first()).toBeVisible()
  await expect(p.getByText('Elegí cómo se le paga a quien cobra.')).toBeVisible()
  await capturar(p, '02-fondeo-errores-por-campo')

  // Inválido real: un periodo sin obligaciones en aportes → 422 AP-CU22-06, traducido; lo escrito se conserva.
  const llenar = async (f: Record<string, string>) => {
    for (const [campo, etiqueta] of [['grupoId', 'Grupo'], ['periodoId', 'Periodo'], ['turnoId', 'Turno'], ['cupoId', 'Cupo'], ['beneficiarioId', 'Beneficiario']]) {
      await p.getByLabel(etiqueta, { exact: true }).fill(f[campo]!)
    }
  }
  await llenar(JSON.parse(E('MESA_FONDEO_SIN_RECAUDO_JSON')))
  await p.getByRole('radio', { name: 'Transferencia bancaria' }).check()
  await p.getByLabel('Fecha programada').fill('2026-12-29')
  await p.getByRole('button', { name: 'Revisar y fondear' }).click()
  await expect(p.getByRole('dialog')).toBeVisible()
  await capturar(p, '03-fondeo-confirmacion')
  const fallida = p.waitForResponse((r) => r.url().endsWith('/entregas/pozo-completo'))
  await p.getByRole('dialog').getByRole('button', { name: 'Fondear el pozo' }).click()
  expect((await fallida).status()).toBe(422)
  await expect(p.getByText('Aportes no respondió: no se fondeó nada.')).toBeVisible()
  await expect(p.getByText('No se pudo confirmar el recaudo')).toHaveCount(0)
  await capturar(p, '04-fondeo-error-del-servidor')

  // Límite real: el turno ya fondeado (por API, misma corrida) → 200 esNuevo=false, el mismo fondeo; nunca otro.
  await llenar(JSON.parse(E('MESA_FONDEO_JSON')))
  await p.getByRole('button', { name: 'Revisar y fondear' }).click()
  const respuesta = p.waitForResponse((r) => r.url().endsWith('/entregas/pozo-completo'))
  await p.getByRole('dialog').getByRole('button', { name: 'Fondear el pozo' }).click()
  const r = await respuesta
  expect(r.status()).toBe(200)
  expect(r.request().headers()['idempotency-key']).toMatch(/^[0-9a-f-]{36}$/)
  expect(((await r.json()) as { entregaId: string }).entregaId).toBe(E('MESA_ENTREGA'))
  await expect(p.getByText('Este turno ya estaba fondeado')).toBeVisible()
  await expect(p.getByText('Pozo del turno (bolsa bruta)')).toBeVisible()
  await capturar(p, '05-fondeo-detalle-real')

  // Inválido real: la entrega todavía no está autorizada (AP-CU28-01) → al campo, traducido.
  await emitir(p, E('MESA_ENTREGA'), E('MESA_CUENTA'))
  await expect(p.getByText('La entrega todavía no está autorizada')).toBeVisible()
  await capturar(p, '06-orden-sin-autorizar')

  // Autoriza OTRA persona (Riesgos, ENTREGA_AUTORIZAR), por el enlace directo a su paso.
  const rie = await sesion(browser, operador('OP_RIE'))
  await ir(rie.page, `/operacion/entregas?paso=autorizar&entrega=${E('MESA_ENTREGA')}`)
  await rie.page.getByRole('button', { name: 'Revisar y autorizar' }).click()
  await expect(rie.page.getByRole('dialog')).toBeVisible()
  await capturar(rie.page, '07-autorizar-confirmacion')
  await rie.page.getByRole('dialog').getByRole('button', { name: 'Autorizar la entrega' }).click()
  await expect(rie.page.getByText('Registrado: la entrega quedó autorizada.')).toBeVisible()
  await capturar(rie.page, '08-autorizada')

  // Inválido real: cuenta de destino que no existe (AP-CU28-02) → al campo de la cuenta, traducido.
  await emitir(p, E('MESA_ENTREGA'), E('MESA_CUENTA_INEXISTENTE'))
  await expect(p.getByText('La cuenta de destino no existe, no está verificada o sigue en su ventana de enfriamiento')).toBeVisible()
  await capturar(p, '09-orden-cuenta-invalida')

  expect(tes.red.errores.filter((e) => !e.includes('status of 4'))).toEqual([])
  expect(rie.red.errores.filter((e) => !e.includes('status of 4'))).toEqual([])
  console.log('respuestas >=400 (tesorería):', JSON.stringify(tes.red.malas))
  console.log('respuestas >=400 (riesgos):', JSON.stringify(rie.red.malas))
  await tes.ctx.close()
  await rie.ctx.close()
})

/**
 * B · Necesita la entrega AUTORIZADA por A y la cuenta del beneficiario verificada y fuera de su enfriamiento. Se separa
 * de A porque el recorrido real deja la entrega autorizada: A no se repite sobre el mismo turno (ver REPORTE).
 */
test('B · orden emitida a la cuenta verificada y repetida sin duplicar', async ({ browser }) => {
  const tes = await sesion(browser, operador('OP_TES'))
  const p = tes.page
  // Correcto real: la orden a la cuenta verificada del beneficiario (pasado su enfriamiento de ensayo).
  const primera = p.waitForResponse((x) => x.url().endsWith('/desembolsos') && x.request().method() === 'POST')
  await emitir(p, E('MESA_ENTREGA'), E('MESA_CUENTA'))
  const r1 = await primera
  expect(r1.status()).toBe(201)
  const orden = (await r1.json()) as { ordenId: string }
  await expect(p.getByText('Orden emitida.')).toBeVisible()
  await capturar(p, '10-orden-emitida')

  // Límite real: repetirla tras recargar sale con OTRA clave → 409 R-DES-01 (una orden viva por entrega): no se crea otra.
  const segunda = p.waitForResponse((x) => x.url().endsWith('/desembolsos') && x.request().method() === 'POST')
  await p.reload()
  await emitir(p, E('MESA_ENTREGA'), E('MESA_CUENTA'))
  const r2 = await segunda
  expect(r2.status()).toBe(409)
  await expect(p.getByText('Esta entrega ya tiene su orden de desembolso viva')).toBeVisible()
  await capturar(p, '11-orden-repetida')

  expect(tes.red.errores.filter((e) => !e.includes('status of 4'))).toEqual([])
  console.log('orden', orden.ordenId, '· respuestas >=400:', JSON.stringify(tes.red.malas))
  await tes.ctx.close()
})

/** C · Re-ejecutable: con la orden de B ya viva, un nuevo envío (otra clave) choca con R-DES-01 (409) y la UI lo explica. */
test('C · la orden ya viva no se duplica: el 409 real se traduce', async ({ browser }) => {
  const tes = await sesion(browser, operador('OP_TES'))
  const p = tes.page
  const respuesta = p.waitForResponse((x) => x.url().endsWith('/desembolsos') && x.request().method() === 'POST')
  await emitir(p, E('MESA_ENTREGA'), E('MESA_CUENTA'))
  expect((await respuesta).status()).toBe(409)
  await expect(p.getByText('Esta entrega ya tiene su orden de desembolso viva')).toBeVisible()
  await expect(p.getByText('Una orden de desembolso viva por entrega')).toHaveCount(0)
  await capturar(p, '11-orden-ya-viva')
  expect(tes.red.errores.filter((e) => !e.includes('status of 4'))).toEqual([])
  console.log('respuestas >=400:', JSON.stringify(tes.red.malas))
  await tes.ctx.close()
})
