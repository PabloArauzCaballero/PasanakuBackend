import type { HttpTestingController } from '@angular/common/http/testing'
import { Component } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { asentar, configurar, filasDe, GW, responder, texto } from '../comun/bandeja.apoyo'
import type { DineroMonedaEnum } from 'clientes/angular/nucleo-financiero/model/dinero'
import type { OrdenPorSimular } from 'clientes/angular/nucleo-financiero/model/ordenPorSimular'
import type { ClaseDeOrden } from './dominio/ordenes-simuladas'
import { OrdenesSimuladas } from './ordenes-simuladas'

/**
 * **UI contra un DOBLE del contrato** (regla 65).
 * Datos SINTÉTICOS. Correcto, límite e inválido; que el saldo se mueva una sola vez lo prueba `CU11SimulacionDeOperacionTest`.
 */
const A = 'a0000000-0000-4000-8000-00000000000a'
const B = 'b0000000-0000-4000-8000-00000000000b'
const orden = (ordenId: string): OrdenPorSimular => ({ ordenId, monto: { monto: '300.00', moneda: 'BOB' as DineroMonedaEnum }, solicitadaEn: '2026-12-25T12:00:00Z' })
const PAGINA = { items: [orden(A), orden(B)], proximoFecha: null, proximoId: null }
const VACIA = { items: [], proximoFecha: null, proximoId: null }

@Component({ imports: [OrdenesSimuladas], template: '<ap-ordenes-simuladas clase="recargas" />' })
class Recargas {}
@Component({ imports: [OrdenesSimuladas], template: '<ap-ordenes-simuladas clase="retiros" />' })
class Retiros {}

describe('OrdenesSimuladas · [UI contra un doble del contrato]', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))
  const lista = (clase: ClaseDeOrden) => http.expectOne((r) => r.method === 'GET' && r.url === `${GW}/pagos-de-prueba/operacion/${clase}`)
  const envio = () => http.expectOne((r) => r.method === 'POST')
  const pulsar = (f: ComponentFixture<unknown>, nombre: string, fila = 0) => {
    const b = [...(f.nativeElement as HTMLElement).querySelectorAll('button')].filter((x) => x.textContent?.includes(nombre))[fila]!
    b.click()
    f.detectChanges()
    return b
  }
  async function abrir(clase: ClaseDeOrden, cuerpo: object = PAGINA, estado = 200) {
    TestBed.inject(Sesion).abrir('t', ['RECARGA_ACREDITAR', 'ENTREGA_EJECUTAR'], 'r')
    const f: ComponentFixture<unknown> = TestBed.createComponent(clase === 'recargas' ? Recargas : Retiros)
    f.detectChanges()
    await responder(f, lista(clase), cuerpo, estado)
    return f
  }

  it('correcto: acreditar una recarga la manda sin cuerpo y con clave, dice el final y vuelve a pedir la lista', async () => {
    const f = await abrir('recargas')
    expect(filasDe<OrdenPorSimular>(f)?.map((o) => o.ordenId)).toEqual([A, B])
    pulsar(f, 'Acreditar')
    const p = envio()
    expect(p.request.url).toBe(`${GW}/pagos-de-prueba/operacion/recargas/${A}/pago`)
    expect(p.request.body).toBeNull()
    expect(p.request.headers.get('Idempotency-Key')).toBeTruthy()
    p.flush({ ordenId: A, estado: 'ACREDITADA' })
    await asentar(f)
    expect(texto(f)).toContain('quedó acreditada')
    await responder(f, lista('recargas'), { ...VACIA, items: [orden(B)] })
    expect(filasDe<OrdenPorSimular>(f)?.map((o) => o.ordenId)).toEqual([B])
  })

  it.each([
    ['Dar por pagado', 'PAGADO', 'PAGADA', 'quedó pagado'],
    ['Rechazar', 'RECHAZADO', 'RECHAZADA', 'volvió al saldo'],
  ])('correcto: «%s» manda %s y cuenta el final', async (nombre, resultado, estado, mensaje) => {
    const f = await abrir('retiros')
    pulsar(f, nombre)
    const p = envio()
    expect(p.request.url).toBe(`${GW}/pagos-de-prueba/operacion/retiros/${A}/desembolso`)
    expect(p.request.body).toEqual({ resultado })
    p.flush({ ordenId: A, estado })
    await asentar(f)
    expect(texto(f)).toContain(mensaje)
    await responder(f, lista('retiros'), VACIA)
  })

  it('correcto: «Rechazar» una recarga llama al rechazo y no dice que la plata volvió: nunca entró', async () => {
    const f = await abrir('recargas')
    pulsar(f, 'Rechazar')
    const p = envio()
    expect(p.request.url).toBe(`${GW}/pagos-de-prueba/operacion/recargas/${A}/rechazo`)
    expect(p.request.body).toBeNull()
    expect(p.request.headers.get('Idempotency-Key')).toBeTruthy()
    p.flush({ ordenId: A, estado: 'RECHAZADA' })
    await asentar(f)
    expect(texto(f)).toContain('quedó rechazada')
    expect(texto(f)).toContain('no se sumó nada')
    expect(texto(f)).not.toContain('volvió al saldo')
    await responder(f, lista('recargas'), VACIA)
  })

  it('límite: mientras una viaja no sale otra, ni de la misma fila ni de otra', async () => {
    const f = await abrir('retiros')
    pulsar(f, 'Dar por pagado')
    expect(pulsar(f, 'Rechazar').disabled).toBe(true)
    expect(pulsar(f, 'Dar por pagado', 1).disabled).toBe(true)
    envio().flush({ ordenId: A, estado: 'PAGADA' }) // expectOne: hay un solo POST
    await asentar(f)
    await responder(f, lista('retiros'), VACIA)
  })

  it('límite: sin órdenes explica cuándo aparecen', async () => {
    expect(texto(await abrir('retiros', VACIA))).toContain('Aparecen cuando alguien pide un retiro en la app')
  })

  it('inválido: retiro ya cerrado con otro final (422) ⇒ lo dice, no afirma un pago y actualiza la lista', async () => {
    const f = await abrir('retiros')
    pulsar(f, 'Dar por pagado')
    envio().flush({ codigo: 'AP-CU11-19', mensaje: 'crudo', trazaId: 't' }, { status: 422, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('ya terminó con otro resultado')
    expect(texto(f)).not.toContain('quedó pagado')
    expect(texto(f)).not.toContain('crudo')
    await responder(f, lista('retiros'), VACIA)
  })

  it.each<[ClaseDeOrden, string, string, string]>([
    ['recargas', 'Acreditar', 'AP-CU10-11', 'es de tu propia billetera'],
    ['retiros', 'Rechazar', 'AP-CU11-27', 'Este retiro es tuyo'],
  ])('inválido: lo propio (%s) lo tiene que simular otra persona, y se dice', async (clase, boton, codigo, mensaje) => {
    const f = await abrir(clase)
    pulsar(f, boton)
    envio().flush({ codigo, mensaje: 'crudo', trazaId: 't' }, { status: 422, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain(mensaje)
    await responder(f, lista(clase), VACIA)
  })

  it('inválido: la orden no existe (404 sin código) ⇒ lo dice sin confirmar nada más', async () => {
    const f = await abrir('recargas')
    pulsar(f, 'Acreditar')
    envio().flush({}, { status: 404, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('ya no está para simular')
    await responder(f, lista('recargas'), VACIA)
  })

  it('inválido: el servidor falla (500) y se reintenta con la MISMA clave', async () => {
    const f = await abrir('recargas')
    pulsar(f, 'Acreditar')
    const primero = envio()
    const clave = primero.request.headers.get('Idempotency-Key')
    primero.flush({}, { status: 500, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('podés reintentar sin duplicar')
    await responder(f, lista('recargas'), PAGINA)
    pulsar(f, 'Acreditar')
    const segundo = envio()
    expect(segundo.request.headers.get('Idempotency-Key')).toBe(clave)
    segundo.flush({ ordenId: A, estado: 'ACREDITADA' })
    await asentar(f)
    await responder(f, lista('recargas'), VACIA)
  })
})
