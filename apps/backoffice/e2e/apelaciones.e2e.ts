import { expect, test, type Page } from '@playwright/test'
import { todas } from './apoyo/capturas-f2'
import { afirmarRed, vigilarRed, type Vigilancia } from './apoyo/red'
import { iniciarSesionDePrueba } from './apoyo/sesion-e2e'

/**
 * CU-25 · Cumplimiento resuelve una apelación · **UI contra DOBLE** (`page.route`, datos SINTÉTICOS) del contrato REAL de
 * `garantia.yaml` 5.3.0 (`listarApelacionesPendientes`, `consultarExpediente`, `resolverApelacion`). No prueba el servicio
 * corriendo: ese recorrido va aparte, con garantía real. Capturas en 360, 768 y 1280, en claro y oscuro.
 */
const ID = 'b3000000-0000-4000-8000-000000000011'
const OTRO = ID.replace(/1$/, '2')
const MOTIVO = 'El extracto confirma que el banco demoró el abono'
const LISTA = /\/incumplimientos\/apelaciones(\?.*)?$/
const DETALLE = new RegExp(`/incumplimientos/${ID}$`)
const RESOLUCION = /\/descargo\/apelacion\/resolucion$/
const dias = (n: number) => new Date(Date.now() + n * 86_400_000).toISOString()

const fila = (sobre: Record<string, unknown>) => ({ expedienteId: ID, codigoExpediente: 'EXP-SINT-0001', tipo: 'APORTE_IMPAGO', severidad: 'GRAVE', montoInvolucrado: { monto: '500.00', moneda: 'BOB' }, presentadaEn: dias(-6), resolverAntesDe: dias(-1), impedimento: null, ...sobre })
const filas = [
  fila({}),
  fila({ expedienteId: OTRO, codigoExpediente: 'EXP-SINT-0002', tipo: 'INCUMPLIMIENTO_PLAN_REGULARIZACION', montoInvolucrado: { monto: '1250.50', moneda: 'BOB' }, presentadaEn: dias(-2), resolverAntesDe: dias(3), impedimento: 'RESOLVIO_EL_DESCARGO' }),
]
const apelacion = { estado: 'PRESENTADA', argumento: 'El banco demoró el abono.\nEn el extracto figura el débito dos días antes del vencimiento.', presentadaEn: dias(-6), resolverAntesDe: dias(-1), resolucion: null, resueltaEn: null, impedimento: null as string | null }
const caso = (sobre: Record<string, unknown> = {}, estado = 'EN_GESTION_COBRANZA') => ({
  expedienteId: ID, codigoExpediente: 'EXP-SINT-0001', tipo: 'APORTE_IMPAGO', severidad: 'GRAVE', estado,
  montoInvolucrado: { monto: '500.00', moneda: 'BOB' }, diasMoraAlDetectar: 30, numeroReincidencia: 1, notificadoEn: dias(-20), fechaLimiteSubsanacion: dias(-15),
  descargo: { descargoId: ID.replace(/1$/, '3'), estado: 'RECHAZADO', argumento: 'Ya pagué, adjunto el comprobante.', evidenciasJson: '["comprobante-0001"]', presentadoEn: dias(-18), resolucion: 'El comprobante no coincide con el aporte', resueltoEn: dias(-8) },
  apelacion: { ...apelacion, ...sobre },
  evidencias: [{ evidenciaId: ID.replace(/1$/, '4'), tipo: 'LOG_SISTEMA', descripcion: 'Cuota vencida y sin pago', urlArchivo: null, hashArchivo: null, fechaHora: dias(-20) }],
})

type Respuesta = { status: number; json: unknown }
const ok = (json: unknown): Respuesta => ({ status: 200, json })
const pagina = (items: unknown[]) => ok({ items, pagina: 1, limite: 25, total: items.length })

async function abrir(page: Page, d: { lista?: Respuesta; detalle?: Respuesta[]; resolucion?: Respuesta }, ruta = '/cumplimiento/apelaciones'): Promise<{ red: Vigilancia; enviados: unknown[] }> {
  const red = vigilarRed(page)
  const enviados: unknown[] = []
  let lecturas = 0
  await page.route(LISTA, (r) => r.fulfill(d.lista ?? pagina(filas)))
  await page.route(DETALLE, (r) => {
    const rs = d.detalle ?? [ok(caso())]
    return r.fulfill(rs[Math.min(lecturas++, rs.length - 1)]!)
  })
  await page.route(RESOLUCION, (r) => {
    enviados.push(r.request().postDataJSON())
    return r.fulfill(d.resolucion ?? { status: 500, json: {} })
  })
  await iniciarSesionDePrueba(page, ['ver:cumplimiento', 'INCUMPLIMIENTO_RESOLVER'], 'OFICIAL_CUMPLIMIENTO')
  await page.evaluate((destino) => {
    history.pushState({}, '', destino)
    window.dispatchEvent(new PopStateEvent('popstate'))
  }, ruta)
  return { red, enviados }
}
const DE_UN_CASO = `/cumplimiento/apelaciones/${ID}`

test('correcto: de la lista al caso y a la decisión, solo con el teclado', async ({ page }) => {
  const { red, enviados } = await abrir(page, {
    detalle: [ok(caso()), ok(caso({ estado: 'ACEPTADA', resolucion: MOTIVO, resueltaEn: dias(0) }, 'SUBSANADO'))],
    resolucion: ok({ apelacionId: OTRO, estado: 'ACEPTADA', estadoDelExpediente: 'SUBSANADO' }),
  })
  await expect(page.getByRole('heading', { level: 1, name: 'Apelaciones por resolver' })).toBeVisible()
  await expect(page.getByText('hace 6 días')).toBeVisible()
  await expect(page.getByText('Plazo vencido')).toBeVisible()
  await expect(page.getByText('Otra persona', { exact: true })).toBeVisible()
  await todas(page, 'a1', 'lista')
  await page.setViewportSize({ width: 1280, height: 900 })

  await page.getByRole('button', { name: /Ver .*EXP-SINT-0001/ }).focus()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { name: 'Lo que alega al apelar' })).toBeVisible()
  await expect(page.getByText('En el extracto figura el débito')).toBeVisible()
  await expect(page.getByText('El comprobante no coincide con el aporte')).toBeVisible()
  await todas(page, 'a2', 'caso')
  await page.setViewportSize({ width: 1280, height: 900 })

  await page.getByRole('button', { name: 'Resolver apelación' }).focus()
  await page.keyboard.press('Enter')
  await expect(page.getByText('Escribí el motivo, hasta 400 caracteres')).toBeVisible()
  await todas(page, 'a3', 'falta-motivo')
  await page.setViewportSize({ width: 1280, height: 900 })

  await page.getByRole('radio', { name: /Aceptar la apelación/ }).focus()
  await page.keyboard.press('Space')
  await page.keyboard.press('Tab')
  await expect(page.getByRole('textbox', { name: 'Motivo de la decisión' })).toBeFocused()
  await page.keyboard.type(MOTIVO)
  await page.keyboard.press('Tab')
  await expect(page.getByRole('button', { name: 'Resolver apelación' })).toBeFocused()
  await page.keyboard.press('Enter')
  const dialogo = page.getByRole('dialog', { name: '¿Aceptar esta apelación?' })
  await expect(dialogo).toBeVisible()
  await todas(page, 'a4', 'confirmar')
  await page.setViewportSize({ width: 1280, height: 900 })
  await page.keyboard.press('Escape')
  await expect(dialogo).toBeHidden()
  await expect(page.getByRole('button', { name: 'Resolver apelación' })).toBeFocused()
  expect(enviados).toEqual([])
  await page.keyboard.press('Enter')
  await dialogo.getByRole('button', { name: 'Resolver apelación' }).focus()
  await page.keyboard.press('Enter')

  await expect(page.getByRole('status').filter({ hasText: 'Apelación aceptada' })).toBeVisible()
  await expect(page.locator('.dicho')).toBeFocused()
  await expect(page.getByText('Esta apelación ya fue resuelta')).toBeVisible()
  expect(enviados).toEqual([{ aceptada: true, resolucion: MOTIVO }])
  await todas(page, 'a5', 'resuelta')
  await afirmarRed(red, [])
})

test('cuatro ojos: a quien resolvió el descargo se le dice antes, y no se le ofrece decidir', async ({ page }) => {
  const { red, enviados } = await abrir(page, { detalle: [ok(caso({ impedimento: 'RESOLVIO_EL_DESCARGO' }))] }, DE_UN_CASO)
  await expect(page.getByText('Vos resolviste el descargo de este caso')).toBeVisible()
  await expect(page.getByRole('button', { name: 'Resolver apelación' })).toHaveCount(0)
  await todas(page, 'b1', 'le-toca-a-otra-persona')
  expect(enviados).toEqual([])
  await afirmarRed(red, [])
})

test('cuatro ojos: si el servidor lo rechaza (AP-CU25-09), se entiende y lo escrito sigue ahí', async ({ page }) => {
  const { red } = await abrir(page, { resolucion: { status: 422, json: { codigo: 'AP-CU25-09', mensaje: 'CRUDO-DEL-SERVIDOR', trazaId: 't' } } }, DE_UN_CASO)
  await page.getByRole('radio', { name: /Rechazar la apelación/ }).check()
  await page.getByRole('textbox', { name: 'Motivo de la decisión' }).fill(MOTIVO)
  await page.getByRole('button', { name: 'Resolver apelación' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Resolver apelación' }).click()
  await expect(page.getByText('No se guardó: vos resolviste el descargo de este caso')).toBeVisible()
  await expect(page.getByText('CRUDO-DEL-SERVIDOR')).toHaveCount(0)
  await expect(page.getByRole('textbox', { name: 'Motivo de la decisión' })).toHaveValue(MOTIVO)
  await todas(page, 'b2', 'rechazo-del-servidor')
  await afirmarRed(red, [{ estado: 422, metodo: 'POST', ruta: RESOLUCION, codigo: 'AP-CU25-09', motivo: 'doble: quien resolvió el descargo (regla 65)' }])
})

test('los otros estados: vacío, cargando y error de la lista', async ({ page }) => {
  await abrir(page, { lista: pagina([]) })
  await expect(page.getByText('No hay apelaciones esperando respuesta.')).toBeVisible()
  await todas(page, 'c1', 'vacio')
  await page.route(LISTA, (r) => r.fulfill({ status: 500, json: { codigo: 'AP-SIS-01', mensaje: 'CRUDO', trazaId: 't' } }))
  await page.getByRole('link', { name: 'Descargos por resolver' }).first().click()
  await page.getByRole('link', { name: 'Apelaciones por resolver' }).first().click()
  await expect(page.getByText('No se pudo cargar la bandeja')).toBeVisible()
  await todas(page, 'c2', 'error')
  let soltar = () => {}
  const espera = new Promise<void>((r) => (soltar = r))
  await page.route(LISTA, async (r) => {
    await espera
    await r.fulfill(pagina(filas))
  })
  await page.getByRole('button', { name: 'Volver a intentar' }).click()
  await expect(page.locator('ap-esqueleto')).toBeVisible()
  await todas(page, 'c3', 'cargando')
  soltar()
  await expect(page.getByText('EXP-SINT-0002')).toBeVisible()
})

test('sin el permiso no se entra ni se ofrece en el menú', async ({ page }) => {
  let pedidos = 0
  await page.route(LISTA, (r) => {
    pedidos++
    return r.fulfill(pagina(filas))
  })
  await iniciarSesionDePrueba(page, ['ver:cumplimiento', 'CUMPLIMIENTO_CASOS'], 'ANALISTA_CUMPLIMIENTO')
  await page.evaluate(() => {
    history.pushState({}, '', '/cumplimiento/apelaciones')
    window.dispatchEvent(new PopStateEvent('popstate'))
  })
  await expect(page).not.toHaveURL(/apelaciones/)
  await expect(page.getByRole('link', { name: 'Apelaciones por resolver' })).toHaveCount(0)
  expect(pedidos).toBe(0)
})
