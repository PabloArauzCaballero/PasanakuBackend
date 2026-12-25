import { createHash, createSign, generateKeyPairSync, randomUUID } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { createServer, type Server } from 'node:http'
import { expect, test, type Page } from '@playwright/test'
import { navegarSinRecargar } from '../e2e/apoyo/sesion-e2e'

/**
 * CU-192 y CU-193 contra `nucleo-financiero` REAL (jar, PostgreSQL y el rol `svc_nucleo_financiero`), sin `page.route` sobre el
 * libro. La prueba pide un retiro por la API, lo paga y lo busca en la pantalla. Fuera del CI: `playwright.real.config.ts`.
 *
 * DOBLES declarados (regla 65), servidos en el 4555: `identidad` (firma los tokens y da por confirmado el autenticador),
 * `entregas` (la cuenta de cobro) y `tarifas` (retiro gratuito). Sin gateway y sin Kafka.
 *
 * Hace falta: el jar en el 8081 con perfil `local`, `RETIRO_DESEMBOLSO_MODO=prueba`, una base con `sql/60_semillas` y
 * `sql/61_dev`, y `JWKS_URI`, `URL_ENTREGAS` y `URL_TARIFAS` en http://127.0.0.1:4555. `LIBRO_*` identifica a la gente sembrada.
 */
const NUCLEO = 'http://127.0.0.1:8081'
const DESTINO = '7e570000-0000-4000-8000-00000000d001'
const env = (n: string) => process.env[`LIBRO_${n}`] ?? ''
const PERSONA = env('PERSONA')
const BILLETERA = env('BILLETERA')
const GRUPO = env('GRUPO')
const OPERADOR = env('OPERADOR')

const { publicKey, privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048 })
const kid = randomUUID()
const b64 = (o: unknown) => Buffer.from(JSON.stringify(o)).toString('base64url')
function firmar(claims: object): string {
  const ahora = Math.floor(Date.now() / 1000)
  const cuerpo = `${b64({ alg: 'RS256', kid, typ: 'JWT' })}.${b64({ iss: 'aportaya-identidad', aud: 'aportaya-nucleo-financiero', iat: ahora, exp: ahora + 290, jti: randomUUID(), ...claims })}`
  return `${cuerpo}.${createSign('RSA-SHA256').update(cuerpo).sign(privateKey, 'base64url')}`
}
const RESPUESTAS: Record<string, [number, unknown]> = {
  '/.well-known/jwks.json': [200, { keys: [{ ...publicKey.export({ format: 'jwk' }), kid, use: 'sig', alg: 'RS256' }] }],
  '/cuentas-bancarias/mia': [200, { cuenta: { cuentaId: DESTINO, numeroEnmascarado: '****4321', entidadFinanciera: 'Banco Sintetico', estado: 'VERIFICADA', moneda: 'BOB', disponibleDesde: '2026-01-01T00:00:00Z' } }],
  '/comisiones/cotizaciones': [422, { codigo: 'AP-CU30-01', mensaje: 'sin concepto', detalle: { gratuita: true } }],
}
let dobles: Server
let retiro = ''

async function enviar(ruta: string, cuerpo: object, estado: number, clave: string = randomUUID()): Promise<Record<string, unknown>> {
  const token = firmar({ sub: PERSONA, rol: 'PARTICIPANTE', permisos: ['BILLETERA_OPERAR', 'BILLETERA_VER'] })
  const r = await fetch(NUCLEO + ruta, { method: 'POST', headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json', 'Idempotency-Key': clave }, body: JSON.stringify(cuerpo) })
  const texto = await r.text()
  expect(r.status, texto).toBe(estado)
  return JSON.parse(texto) as Record<string, unknown>
}

/** Lo que daría `identidad` tras el código del autenticador: sirve para ese acto y para ningún otro. */
function evidencia(proposito: string, version: string, destino: string, monto: string, clave: string): string {
  const ligadura = createHash('sha256').update([version, BILLETERA, destino, monto, 'BOB', clave].join('|')).digest('hex')
  return firmar({ sub: PERSONA, proposito, desafio_id: randomUUID(), acr: 'mfa', amr: ['totp'], ligadura })
}

test.beforeAll(async () => {
  dobles = createServer((q, r) => {
    const [estado, cuerpo] = RESPUESTAS[new URL(q.url ?? '/', 'http://x').pathname] ?? [500, {}]
    q.resume().on('end', () => r.writeHead(estado, { 'Content-Type': 'application/json' }).end(JSON.stringify(cuerpo)))
  })
  await new Promise<void>((listo) => dobles.listen(4555, '127.0.0.1', listo))
  const clave = randomUUID()
  const evidenciaMfa = evidencia('RETIRO', 'retiro-v1', DESTINO, '12.34', clave)
  const orden = await enviar('/billetera/retiros', { cuentaBilleteraId: BILLETERA, monto: { monto: '12.34', moneda: 'BOB' }, instrumentoDestinoId: DESTINO, evidenciaMfa }, 201, clave)
  retiro = String(orden['ordenRetiroId'])
  await enviar(`/pagos-de-prueba/retiros/${retiro}/desembolso`, { resultado: 'PAGADO' }, 200)
  // Mover saldo pide siempre segundo factor: la evidencia va ligada al destino que informa el servidor, al importe y a la clave.
  const destino = { tipo: 'GRUPO', valor: GRUPO }
  const { destinoDeConfirmacion } = await enviar('/billetera/transferencias/destino', destino, 200)
  const claveT = randomUUID()
  await enviar('/billetera/transferencias', { cuentaOrigenId: BILLETERA, destino, monto: { monto: '5.67', moneda: 'BOB' }, concepto: 'Prueba sintetica', evidenciaMfa: evidencia('TRANSFERENCIA', 'transferencia-v1', String(destinoDeConfirmacion), '5.67', claveT) }, 201, claveT)
})
test.afterAll(() => dobles.close())

/** Entra por la pantalla de ingreso; el token lo firma el doble y el servidor real lo verifica. */
async function entrar(page: Page, permisos: string[], delServidor = permisos): Promise<void> {
  // `delServidor` distinto de `permisos` prueba que el menú no es la barrera: la pantalla cree una cosa y el servidor otra.
  if (delServidor !== permisos) await page.route('**/api/v1/contabilidad/**', (r) => r.continue({ headers: { ...r.request().headers(), authorization: `Bearer ${firmar({ sub: OPERADOR, rol: 'BACKOFFICE', permisos: delServidor })}` } }))
  await page.route('**/ingreso', async (route) => {
    const respuesta = await route.fetch()
    await route.fulfill({ response: respuesta, body: (await respuesta.text()).replace('</head>', '<meta name="aportaya-gateway" content="/api/v1"></head>') })
  }, { times: 1 })
  await page.route('**/api/v1/sesiones', async (route) => {
    const conFactor = Boolean((route.request().postDataJSON() as { factor?: unknown }).factor)
    const comun = { sesionId: randomUUID(), expiraEn: new Date(Date.now() + 290_000).toISOString(), dispositivoConfiable: true }
    await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(conFactor ? { ...comun, requiereFactorAdicional: false, tokenAcceso: firmar({ sub: OPERADOR, rol: 'BACKOFFICE', permisos }) } : { ...comun, requiereFactorAdicional: true }) })
  })
  await page.route('**/api/v1/sesion/factores/totp', (r) => r.fulfill({ status: 200, contentType: 'application/json', body: '{"confirmado":true}' }))
  await page.goto('/ingreso')
  await page.getByLabel('Correo o teléfono').fill('71234567')
  await page.getByLabel('Contraseña', { exact: true }).fill('contrasena-e2e')
  await page.getByRole('button', { name: 'Continuar' }).click()
  await page.getByLabel(/Código (de verificación|del autenticador|del correo)/).fill('123456')
  await page.waitForURL(/\/tablero$/)
}
/** Lo que las semillas le dan a cada rol (`rol_permiso`), en lo que toca al libro. */
const AUDITOR = ['AUDITORIA_LEER', 'CONTABILIDAD_LIBRO_LEER', 'CONTABILIDAD_ERP_REPORTES']
const TESORERIA = ['AUDITORIA_LEER', 'CONTABILIDAD_LIBRO_LEER', 'CONTABILIDAD_ERP_COBRAR', 'CONTABILIDAD_ERP_PAGAR']
const foto = (page: Page, nombre: string) => page.screenshot({ path: `../../.playwright/backoffice-real/libro/${nombre}.png`, fullPage: true })

test('un retiro real: de la operación a su asiento, con debe y haber', async ({ page }) => {
  await entrar(page, AUDITOR)
  await navegarSinRecargar(page, `/contabilidad/operaciones/RETIRO/${retiro}`)
  await expect(page.getByText('12,34').first()).toBeVisible()
  await foto(page, 'operacion-retiro')
  await page.getByRole('link', { name: /asiento/i }).filter({ hasNotText: /libro|control/i }).first().click()
  await expect(page.getByText('Cuadra: el debe')).toBeVisible()
  const lineas = page.getByRole('table').first()
  await expect(lineas.getByRole('row').filter({ hasText: '2.1.01' })).toContainText('12,34')
  await expect(lineas.getByRole('row').filter({ hasText: '1.1.01' })).toContainText('12,34')
  await foto(page, 'asiento-retiro')
})

test('filtrar por retiro y exportar: el archivo trae lo filtrado', async ({ page }) => {
  await entrar(page, AUDITOR)
  await navegarSinRecargar(page, '/contabilidad/asientos')
  await expect(page.getByRole('row').filter({ hasText: retiro })).toBeVisible()
  await foto(page, 'libro')
  await page.getByLabel('Tipo de operación').selectOption('RETIRO')
  await page.getByRole('button', { name: 'Aplicar filtros' }).click()
  await expect(page).toHaveURL(/RETIRO/)
  await expect(page.getByRole('row').filter({ hasText: retiro })).toBeVisible()
  await expect(page.getByRole('row').filter({ hasText: 'Recarga de saldo' })).toHaveCount(0)
  await foto(page, 'libro-filtrado')
  const espera = page.waitForEvent('download')
  await page.getByRole('button', { name: 'Exportar' }).click()
  const archivo = readFileSync(await (await espera).path(), 'utf8')
  expect(archivo).toContain(retiro)
  const total = /Total BOB,Debe,([\d.]+),Haber,([\d.]+)/.exec(archivo)
  expect(total?.[1]).toBe(total?.[2])
  console.log('EXPORTADO', total?.[0], /Cantidad de asientos,\d+/.exec(archivo)?.[0])
})

test('control: la transferencia real figura como sin regla contable', async ({ page }) => {
  await entrar(page, TESORERIA)
  await navegarSinRecargar(page, '/contabilidad/control')
  await expect(page.getByRole('row').filter({ hasText: 'Transferencia entre personas' }).first()).toContainText('Todavía no genera asiento')
  await foto(page, 'control')
  await page.getByRole('row').filter({ hasText: '5,67' }).getByRole('link', { name: 'Ver la operación' }).first().click()
  await expect(page.getByRole('heading', { level: 1, name: 'Transferencia entre personas' })).toBeVisible()
  await expect(page.getByText('Este tipo de operación todavía no genera asiento')).toBeVisible()
  await foto(page, 'operacion-transferencia')
})

test('sin permiso: la ruta no abre, y si el cliente se saltea la guardia el servidor real responde 403', async ({ page }) => {
  await entrar(page, ['AUDITORIA_LEER', 'SYSTEMS_ADMIN'])
  await navegarSinRecargar(page, '/contabilidad/asientos')
  await expect(page).toHaveURL(/\/tablero$/)
  await expect(page.getByRole('link', { name: 'Libro de asientos' })).toHaveCount(0)

  await page.unrouteAll()
  await entrar(page, AUDITOR, ['AUDITORIA_LEER', 'SYSTEMS_ADMIN'])
  const respuesta = page.waitForResponse((r) => r.url().includes('/contabilidad/asientos'))
  await navegarSinRecargar(page, '/contabilidad/asientos')
  expect((await respuesta).status()).toBe(403)
  await expect(page.getByText(retiro)).toHaveCount(0)
  await foto(page, 'sin-permiso')
})

test('leer no alcanza para exportar', async ({ page }) => {
  await entrar(page, TESORERIA)
  await navegarSinRecargar(page, '/contabilidad/asientos')
  await expect(page.getByRole('row').filter({ hasText: retiro })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Exportar' })).toHaveCount(0)
  const r = await fetch(`${NUCLEO}/contabilidad/asientos/exportacion`, { headers: { Authorization: `Bearer ${firmar({ sub: OPERADOR, rol: 'BACKOFFICE', permisos: TESORERIA })}` } })
  expect(r.status).toBe(403)
})
