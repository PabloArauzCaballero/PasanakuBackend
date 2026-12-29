import type { ComponentFixture } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { asentar, boton, botonConfirmar, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { situacion, validarBorrado, validarRespuesta, type DetalleDeDerecho } from '../dominio/cu07-derechos'
import { PantallaDeDerecho } from './pantalla-de-derecho'
import { textosDerechos as T } from './textos'

/** CU-07 · contra un doble HTTP con la forma de auditoria 1.1.0 (correcto, límite e inválido). Datos sintéticos. */
const URL = `${GW}/auditoria/derechos/s-1`
const RESPUESTA = 'Corregimos lo que pediste.'
const POSIBLES = [{ respuesta: 'CUMPLIDO', resultado: 'ATENDIDA', texto: RESPUESTA }, { respuesta: 'SIN_RESPALDO', resultado: 'RECHAZADA', texto: 'No pudimos comprobar lo que pediste corregir.' }]
const PENDIENTES = [{ respuesta: 'CUENTA_CON_PENDIENTES', resultado: 'RECHAZADA', texto: 'Tu cuenta no puede tener saldo.' }]
const pedido = (cambios: object = {}) => ({ solicitudId: 's-1', titularId: '07000000-0000-4000-8000-00000000beef', tipo: 'RECTIFICACION', descripcion: 'Mi apellido está mal escrito', estado: 'RECIBIDA', recibidaEn: '2026-12-24T12:00:00Z', vence: '2999-01-15T23:59:59Z', esPropia: false, propuestoPorVos: false, borradoAprobado: false, borradoHabilitado: true, retenidoPorLey: [], esperaConfirmacion: false, respuestasPosibles: POSIBLES, ...cambios }) as unknown as DetalleDeDerecho
const PROPUESTO = { tipo: 'CANCELACION', estado: 'EN_PROCESO', esperaConfirmacion: true, respuestasPosibles: PENDIENTES, motivoDelBorrado: 'Sin saldo ni deudas', ultimaActividad: '2026-01-15', retenidoPorLey: ['pago (Código de Comercio art. 52)'] }

const el = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
async function abrir(d: DetalleDeDerecho) {
  const m = montar(PantallaDeDerecho, ['DERECHOS_DATOS_ATENDER'], 'OPERADOR', { solicitudId: 's-1' })
  m.http.expectOne(URL).flush(d)
  await asentar(m.fixture)
  return m
}
async function tocar(f: ComponentFixture<unknown>, b: HTMLButtonElement | undefined) {
  b!.click()
  await asentar(f)
}
async function escribir(f: ComponentFixture<unknown>, etiqueta: string, valor: string) {
  const label = [...el(f).querySelectorAll('label')].find((l) => l.textContent?.includes(etiqueta))!
  const campo = el(f).querySelector<HTMLInputElement | HTMLTextAreaElement>(`#${label.htmlFor}`)!
  campo.value = valor
  campo.dispatchEvent(new Event('input'))
  await asentar(f)
}

describe('PantallaDeDerecho · CU-07', () => {
  it('correcto: responde con confirmación, una sola vez, y vuelve a leer lo que quedó', async () => {
    const { fixture, http } = await abrir(pedido())
    expect(textoDe(fixture)).toContain('Mi apellido está mal escrito')
    expect(textoDe(fixture)).toContain(T.detalle.plazo)
    el(fixture).querySelector<HTMLInputElement>('input[type=radio][value=CUMPLIDO]')!.click()
    await asentar(fixture)
    expect(textoDe(fixture), 've lo que va a leer la persona antes de enviarlo').toContain(RESPUESTA)
    await escribir(fixture, T.responder.nota, '  Lo comprobé con su cédula ')
    await tocar(fixture, boton(fixture, T.responder.enviar))
    await tocar(fixture, botonConfirmar(fixture))
    const envio = http.expectOne({ method: 'POST', url: `${URL}/respuesta` })
    expect(envio.request.body).toEqual({ respuesta: 'CUMPLIDO', notaInterna: 'Lo comprobé con su cédula' })
    expect(envio.request.headers.has('Idempotency-Key')).toBe(true)
    envio.flush({ solicitudId: 's-1', estado: 'ATENDIDA', borradoAprobado: false })
    http.expectOne(URL).flush(pedido({ estado: 'ATENDIDA', respuesta: RESPUESTA }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.responder.hecho)
    expect(el(fixture).querySelector('form')).toBeNull()
  })

  it('inválido: sin elegir la respuesta lo marca y no llama; no hay dónde escribirle a la persona', async () => {
    const { fixture, http } = await abrir(pedido())
    expect(el(fixture).querySelectorAll('textarea')).toHaveLength(1)
    expect(textoDe(fixture)).toContain(T.responder.notaAyuda)
    await tocar(fixture, boton(fixture, T.responder.enviar))
    expect(textoDe(fixture)).toContain(T.errores.respuesta)
    http.expectNone(`${URL}/respuesta`)
  })

  it('borrar apagado: lo explica, no ofrece confirmar y deja descartar', async () => {
    const { fixture } = await abrir(pedido({ ...PROPUESTO, borradoHabilitado: false }))
    expect(textoDe(fixture)).toContain(T.borrado.apagado)
    expect(boton(fixture, T.borrado.confirmar)).toBeUndefined()
    expect(boton(fixture, T.borrado.descartar)).toBeDefined()
  })

  it('borrar: propone con lo que comprobó; para rechazar no ofrece decir que se cumplió', async () => {
    const { fixture, http } = await abrir(pedido({ tipo: 'CANCELACION', respuestasPosibles: PENDIENTES }))
    expect(el(fixture).querySelectorAll('input[type=radio]')).toHaveLength(1)
    await tocar(fixture, boton(fixture, T.borrado.proponer))
    expect(textoDe(fixture)).toContain(T.errores.fecha)
    expect(textoDe(fixture)).toContain(T.errores.motivo)
    await escribir(fixture, T.borrado.fecha, '2026-01-15')
    await escribir(fixture, T.borrado.motivo, 'Sin saldo ni deudas')
    await tocar(fixture, boton(fixture, T.borrado.proponer))
    const envio = http.expectOne({ method: 'POST', url: `${URL}/borrado` })
    expect(envio.request.body).toEqual({ ultimaActividad: '2026-01-15', motivo: 'Sin saldo ni deudas' })
    envio.flush({ solicitudId: 's-1', estado: 'EN_PROCESO', borradoAprobado: false })
    http.expectOne(URL).flush(pedido({ ...PROPUESTO, propuestoPorVos: true }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.borrado.espera)
    expect(boton(fixture, T.borrado.confirmar)).toBeUndefined()
  })

  it('segunda firma: ve lo que se guarda, confirma, y queda en proceso sin decir que ya se borró', async () => {
    const { fixture, http } = await abrir(pedido(PROPUESTO))
    expect(textoDe(fixture)).toContain('Pago (Código de Comercio art. 52)')
    expect(textoDe(fixture)).toContain(T.esperaFirma)
    await tocar(fixture, boton(fixture, T.borrado.confirmar))
    await tocar(fixture, botonConfirmar(fixture))
    http.expectOne({ method: 'POST', url: `${URL}/borrado/confirmacion` }).flush({ solicitudId: 's-1', estado: 'EN_PROCESO', borradoAprobado: true })
    http.expectOne(URL).flush(pedido({ ...PROPUESTO, borradoAprobado: true }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.borrado.aprobado)
    expect(textoDe(fixture)).toContain(T.aprobado)
    expect(boton(fixture, T.borrado.descartar)).toBeUndefined()
  })

  it('límite: si otra persona ya actuó, lo dice y vuelve a leer', async () => {
    const { fixture, http } = await abrir(pedido(PROPUESTO))
    await tocar(fixture, boton(fixture, T.borrado.descartar))
    rechazar(http.expectOne({ method: 'POST', url: `${URL}/borrado/descarte` }), 422, 'AP-CU07-05')
    http.expectOne(URL).flush(pedido({ ...PROPUESTO, borradoAprobado: true }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Este pedido ya cambió')
  })

  it('el pedido propio no se puede atender; el que no existe orienta a volver; un error se reintenta', async () => {
    expect(el((await abrir(pedido({ esPropia: true }))).fixture).querySelector('form')).toBeNull()
  })

  it('no existe: orienta a volver', async () => {
    const { fixture, http } = montar(PantallaDeDerecho, ['DERECHOS_DATOS_ATENDER'], 'OPERADOR', { solicitudId: 's-1' })
    expect(el(fixture).querySelector('ap-esqueleto')).toBeTruthy()
    rechazar(http.expectOne(URL), 422, 'AP-CU07-05')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.detalle.noExiste)
  })

  it('error: ofrece volver a intentar', async () => {
    const { fixture, http } = montar(PantallaDeDerecho, ['DERECHOS_DATOS_ATENDER'], 'OPERADOR', { solicitudId: 's-1' })
    rechazar(http.expectOne(URL), 500, 'AP-INT-01')
    await asentar(fixture)
    await tocar(fixture, boton(fixture, 'Volver a intentar'))
    http.expectOne(URL).flush(pedido())
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Mi apellido está mal escrito')
  })

  it('dominio: la situación dice primero lo vencido, y los límites son los del contrato', () => {
    const ahora = '2026-12-25T00:00:00Z'
    expect(situacion({ estado: 'RECIBIDA', borradoAprobado: false, vence: '2026-12-24T00:00:00Z' }, ahora).texto).toBe(T.vencida)
    expect(situacion({ estado: 'ATENDIDA', borradoAprobado: false, vence: '2026-12-24T00:00:00Z' }, ahora).texto).toBe('Atendida')
    expect(situacion({ estado: 'EN_PROCESO', borradoAprobado: false, vence: '2027-01-01T00:00:00Z', esperaConfirmacion: true }, ahora).texto).toBe(T.esperaFirma)
    expect(validarRespuesta('CUMPLIDO', '')).toEqual({})
    expect(validarRespuesta('CUMPLIDO', 'x'.repeat(2001)).nota).toBeTruthy()
    expect(validarBorrado('2026-12-25', 'x'.repeat(10), '2026-12-25')).toEqual({})
    expect(validarBorrado('2026-12-26', 'x'.repeat(10), '2026-12-25').fecha).toBeTruthy()
  })
})
