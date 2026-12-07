import { expect, test, type Page } from '@playwright/test'
import { afirmarRed, vigilarRed, type Vigilancia } from './apoyo/red'
import { iniciarSesionDePrueba } from './apoyo/sesion-e2e'

/**
 * P-12 · Cumplimiento resuelve un descargo · **UI contra DOBLE** (`page.route`, datos SINTÉTICOS) del contrato REAL de
 * `garantia.yaml` 1.6.0 (`listarDescargosPendientes`, `consultarExpediente`, `resolverDescargo`). No prueba el servicio
 * corriendo: la integración real queda declarada como no cubierta (regla 80.3.10). Tres niveles + cuatro estados.
 */
const ID = 'b3000000-0000-4000-8000-000000000011'
const CAPTURAS = '../../docs/trabajo/2026-12-02-ejec15-portal-stepup-v2/evidencia/capturas-p12-descargos'
const FUNDAMENTO = 'El comprobante no coincide con el aporte'
const LISTA = /\/incumplimientos(\?.*)?$/
const DETALLE = /\/incumplimientos\/[^/?]+$/
const RESOLUCION = /\/incumplimientos\/[^/]+\/descargo\/resolucion$/

const fila = { expedienteId: ID, codigoExpediente: 'EXP-PRUEBA-0001', tipo: 'APORTE_IMPAGO', severidad: 'GRAVE', estadoDelDescargo: 'PRESENTADO', montoInvolucrado: { monto: '500.00', moneda: 'BOB' }, presentadoEn: '2026-12-02T10:00:00Z' }
const presentado = { descargoId: 'b3000000-0000-4000-8000-000000000012', estado: 'PRESENTADO', argumento: 'Ya pagué, adjunto el comprobante del banco.', evidenciasJson: '["comprobante-0001","captura-0002"]', presentadoEn: '2026-12-02T10:00:00Z', resolucion: null, resueltoEn: null }
const expediente = (descargo: unknown = presentado, estado = 'NOTIFICADO') => ({
  expedienteId: ID, codigoExpediente: 'EXP-PRUEBA-0001', tipo: 'APORTE_IMPAGO', severidad: 'GRAVE', estado,
  montoInvolucrado: { monto: '500.00', moneda: 'BOB' }, diasMoraAlDetectar: 30, numeroReincidencia: 1,
  notificadoEn: '2026-12-01T10:00:00Z', fechaLimiteSubsanacion: '2026-12-06T10:00:00Z', descargo,
  evidencias: [{ evidenciaId: 'b3000000-0000-4000-8000-000000000013', tipo: 'LOG_SISTEMA', descripcion: 'Recordatorios acusados', urlArchivo: null, hashArchivo: 'ab12cd34ef56', fechaHora: '2026-12-01T10:00:00Z' }],
})

async function capturar(page: Page, nombre: string): Promise<void> {
  for (const v of [{ n: '390', w: 390, h: 844 }, { n: '768', w: 768, h: 1024 }, { n: '1440', w: 1440, h: 900 }]) {
    for (const tema of ['light', 'dark'] as const) {
      await page.setViewportSize({ width: v.w, height: v.h })
      await page.emulateMedia({ colorScheme: tema })
      await page.evaluate(() => window.scrollTo(0, 0))
      await page.screenshot({ path: `${CAPTURAS}/${nombre}-${v.n}-${tema}.png`, fullPage: true, animations: 'disabled' })
    }
  }
  await page.setViewportSize({ width: 1280, height: 900 })
  await page.emulateMedia({ colorScheme: 'light' })
}

type Respuesta = { status: number; body: unknown }
type Dobles = { lista?: Respuesta[]; detalle?: Respuesta[]; resolucion?: Respuesta[] }
type Estado = { red: Vigilancia; resoluciones: unknown[] }

const siguiente = (pedidos: number, rs: Respuesta[] = []): Respuesta => rs[Math.min(pedidos, rs.length) - 1] ?? { status: 500, body: {} }

async function abrir(page: Page, d: Dobles, permisos = ['ver:cumplimiento', 'INCUMPLIMIENTO_RESOLVER'], ruta = '/cumplimiento/descargos'): Promise<Estado> {
  const estado: Estado = { red: vigilarRed(page), resoluciones: [] }
  const cuentas = { lista: 0, detalle: 0, resolucion: 0 }
  const responder = (r: Parameters<Parameters<Page['route']>[1]>[0], x: Respuesta) => r.fulfill({ status: x.status, contentType: 'application/json', body: JSON.stringify(x.body) })
  await page.route(RESOLUCION, (r) => {
    estado.resoluciones.push(r.request().postDataJSON())
    return responder(r, siguiente(++cuentas.resolucion, d.resolucion))
  })
  await page.route(DETALLE, (r) => responder(r, siguiente(++cuentas.detalle, d.detalle)))
  await page.route(LISTA, (r) => responder(r, siguiente(++cuentas.lista, d.lista)))
  await iniciarSesionDePrueba(page, permisos, 'ANALISTA_CUMPLIMIENTO')
  await page.evaluate((destino) => {
    history.pushState({}, '', destino)
    window.dispatchEvent(new PopStateEvent('popstate'))
  }, ruta)
  return estado
}

const paginaCon = (items: unknown[]) => ({ items, pagina: 1, limite: 25, total: items.length })

test('correcto: de la cola al expediente, lee, resuelve con confirmación y ve lo que quedó guardado', async ({ page }) => {
  const resuelto = { ...presentado, estado: 'RECHAZADO', resolucion: FUNDAMENTO, resueltoEn: '2026-12-07T10:00:00Z' }
  const estado = await abrir(page, {
    lista: [{ status: 200, body: paginaCon([fila]) }],
    detalle: [{ status: 200, body: expediente() }, { status: 200, body: expediente(resuelto, 'EN_GESTION_COBRANZA') }],
    resolucion: [{ status: 200, body: { descargoId: presentado.descargoId, estadoDelDescargo: 'RECHAZADO', estadoDelExpediente: 'EN_GESTION_COBRANZA' } }],
  })
  await expect(page.getByRole('heading', { name: 'Descargos por resolver' })).toBeVisible()
  await expect(page.getByText('EXP-PRUEBA-0001').first()).toBeVisible()
  const menu = page.getByRole('navigation', { name: 'Secciones del backoffice' })
  await expect(menu.getByRole('link', { name: 'Descargos por resolver' })).toBeVisible()
  await expect(menu.getByRole('link', { name: 'Inicio' })).toHaveCount(0)
  await capturar(page, 'c1-lista')
  await page.getByRole('button', { name: /Ver .*EXP-PRUEBA-0001/ }).click()
  await expect(page.getByText('Ya pagué, adjunto el comprobante del banco.')).toBeVisible()
  await expect(page.getByText('comprobante-0001')).toBeVisible()
  await expect(page.getByText('Registro del sistema: Recordatorios acusados')).toBeVisible()
  await capturar(page, 'c2-expediente')
  await page.getByRole('button', { name: 'Resolver descargo' }).click()
  await expect(page.getByText('Elegí si aceptás o rechazás el descargo.')).toBeVisible()
  await expect(page.getByText('Escribí el fundamento, hasta 400 caracteres: sin él no se resuelve.')).toBeVisible()
  await expect(page.getByRole('dialog')).toHaveCount(0)
  expect(estado.resoluciones).toEqual([])
  await capturar(page, 'c3-errores-por-campo')
  await page.getByRole('radio', { name: /Rechazar el descargo/ }).check()
  await page.getByLabel('Fundamento de la decisión').fill(FUNDAMENTO)
  await page.getByRole('button', { name: 'Resolver descargo' }).click()
  const dialogo = page.getByRole('dialog')
  await expect(dialogo).toContainText('¿Rechazar este descargo?')
  expect(estado.resoluciones).toEqual([])
  await capturar(page, 'c4-confirmacion')
  await page.keyboard.press('Escape')
  await expect(dialogo).toHaveCount(0)
  await page.getByRole('button', { name: 'Resolver descargo' }).click()
  await dialogo.getByRole('button', { name: 'Resolver descargo' }).click()
  await expect(page.getByText('Descargo rechazado. El expediente pasó a gestión de cobranza.')).toBeVisible()
  await expect(page.getByText('Este descargo ya fue resuelto.')).toBeVisible()
  expect(estado.resoluciones).toEqual([{ aceptado: false, resolucion: FUNDAMENTO }])
  await capturar(page, 'c5-resuelto')
  await afirmarRed(estado.red, [])
})

test('vacío: la cola sin pendientes dice por qué y que no hay nada que hacer', async ({ page }) => {
  const estado = await abrir(page, { lista: [{ status: 200, body: paginaCon([]) }] })
  await expect(page.getByText('No hay descargos esperando resolución.')).toBeVisible()
  await expect(page.getByText('Cuando un participante presente su descargo dentro del plazo, aparece acá.')).toBeVisible()
  await capturar(page, 'c6-vacio')
  await afirmarRed(estado.red, [])
})

test('error: la cola con 500 ofrece reintentar sin texto crudo; el expediente inexistente (404) orienta', async ({ page }) => {
  const estado = await abrir(page, { lista: [{ status: 500, body: { codigo: 'AP-SIS-01', mensaje: 'CRUDO', trazaId: 't1' } }, { status: 200, body: paginaCon([fila]) }], detalle: [{ status: 404, body: { codigo: 'AP-CU25-02', mensaje: 'CRUDO', trazaId: 't2' } }] })
  await expect(page.getByText('No se pudo cargar la bandeja')).toBeVisible()
  await expect(page.getByText('CRUDO')).toHaveCount(0)
  await capturar(page, 'c7-error-lista')
  await page.getByRole('button', { name: 'Volver a intentar' }).click()
  await expect(page.getByText('EXP-PRUEBA-0001').first()).toBeVisible()
  await page.getByRole('button', { name: /Ver .*EXP-PRUEBA-0001/ }).click()
  await expect(page.getByText('Ese expediente no existe o no podés verlo.')).toBeVisible()
  await capturar(page, 'c8-expediente-inexistente')
  await afirmarRed(estado.red, [
    { estado: 500, metodo: 'GET', ruta: LISTA, codigo: 'AP-SIS-01', motivo: 'doble: garantía falla (estado de error, regla 95.2)' },
    { estado: 404, metodo: 'GET', ruta: DETALLE, codigo: 'AP-CU25-02', motivo: 'doble: el expediente no existe (nivel inválido)' },
  ])
})

test('inválido: el imputado no resuelve lo suyo (422 AP-CU25-05) y se conserva lo escrito', async ({ page }) => {
  const estado = await abrir(page, { detalle: [{ status: 200, body: expediente() }], resolucion: [{ status: 422, body: { codigo: 'AP-CU25-05', mensaje: 'CRUDO', trazaId: 't3' } }] }, undefined, `/cumplimiento/descargos/${ID}`)
  await page.getByRole('radio', { name: /Aceptar el descargo/ }).check()
  await page.getByLabel('Fundamento de la decisión').fill(FUNDAMENTO)
  await page.getByRole('button', { name: 'Resolver descargo' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Resolver descargo' }).click()
  await expect(page.getByText('Quien resuelve no puede ser la persona imputada.')).toBeVisible()
  await expect(page.getByText('CRUDO')).toHaveCount(0)
  await expect(page.getByLabel('Fundamento de la decisión')).toHaveValue(FUNDAMENTO)
  await capturar(page, 'c9-imputado')
  await afirmarRed(estado.red, [{ estado: 422, metodo: 'POST', ruta: RESOLUCION, codigo: 'AP-CU25-05', motivo: 'doble: el imputado intenta resolver (nivel inválido, regla 65)' }])
})

test('límite: sin respuesta (503) no afirma que se guardó, conserva lo escrito y deja reintentar', async ({ page }) => {
  const estado = await abrir(page, { detalle: [{ status: 200, body: expediente() }], resolucion: [{ status: 503, body: { codigo: 'AP-SIS-01', mensaje: 'CRUDO', trazaId: 't4' } }] }, undefined, `/cumplimiento/descargos/${ID}`)
  await page.getByRole('radio', { name: /Rechazar el descargo/ }).check()
  await page.getByLabel('Fundamento de la decisión').fill(FUNDAMENTO)
  await page.getByRole('button', { name: 'Resolver descargo' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Resolver descargo' }).click()
  await expect(page.getByText('No se pudo resolver el descargo.')).toBeVisible()
  await expect(page.getByLabel('Fundamento de la decisión')).toHaveValue(FUNDAMENTO)
  await expect(page.getByRole('button', { name: 'Resolver descargo' })).toBeEnabled()
  await capturar(page, 'c10-sin-respuesta')
  await afirmarRed(estado.red, [{ estado: 503, metodo: 'POST', ruta: RESOLUCION, codigo: 'AP-SIS-01', motivo: 'doble: garantía no responde (nivel límite, regla 65)' }])
})
