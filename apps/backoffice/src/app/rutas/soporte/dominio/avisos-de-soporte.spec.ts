import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { A, configurar, esperas, SocketDePrueba } from '../soporte.apoyo'
import { AvisosDeSoporte, type Novedad } from './avisos-de-soporte'

const BOLETO = `${A}/tiempo-real/boletos`
const boleto = (n: number) => ({ boleto: `b${n}`, venceEn: '2026-12-21T13:01:00Z', ruta: '/api/v1/conversaciones/tiempo-real', subprotocolo: 'aportaya.chat.v1' })
const tic = () => new Promise((r) => setTimeout(r, 0))
const vigentes = () => esperas.filter((e) => !e.cancelada)

describe('AvisosDeSoporte · ADR-075', () => {
  async function conectado(alConectar?: (x: { primera: boolean }) => void) {
    const http = configurar(undefined, [AvisosDeSoporte])
    const s = TestBed.inject(AvisosDeSoporte)
    if (alConectar) s.conectado.subscribe(alConectar)
    s.iniciar()
    http.expectOne(BOLETO).flush(boleto(1))
    await tic()
    const socket = SocketDePrueba.ultimo!
    socket.onopen!()
    socket.marco({ tipo: 'listo' })
    return { http, s, socket }
  }

  it('correcto · el boleto va en el primer marco y nunca en la URL; late y avisa', async () => {
    const { s, socket } = await conectado()
    const recibidas: Novedad[] = []
    s.novedades.subscribe((n) => recibidas.push(n))
    expect(socket.url).not.toContain('b1')
    expect(JSON.parse(socket.enviados[0]!)).toEqual({ tipo: 'autenticar', boleto: 'b1' })
    expect(s.estado()).toBe('en-vivo')
    socket.marco({ tipo: 'ping', n: 7 })
    expect(JSON.parse(socket.enviados[1]!)).toEqual({ tipo: 'pong', n: 7 })
    socket.marco({ tipo: 'novedad_soporte', ticketId: 't', secuencia: 3, version: 9 })
    socket.marco({ tipo: 'evento', conversacionId: 'c' })
    socket.onmessage!({ data: 'no es json' })
    expect(recibidas).toEqual([{ ticketId: 't', secuencia: 3, version: 9 }])
  })

  it('límite · cada «listo» avisa, también el primero; tras un corte pide OTRO boleto', async () => {
    const conexiones: boolean[] = []
    const { http, s, socket } = await conectado((x) => conexiones.push(x.primera))
    expect(conexiones).toEqual([true])
    socket.onclose!({ code: 1006 })
    expect(s.estado()).toBe('reintentando')
    expect(vigentes().at(-1)!.ms).toBe(500)
    vigentes().at(-1)!.f()
    http.expectOne(BOLETO).flush(boleto(2))
    await tic()
    const nuevo = SocketDePrueba.ultimo!
    nuevo.onopen!()
    expect(JSON.parse(nuevo.enviados[0]!).boleto).toBe('b2')
    nuevo.marco({ tipo: 'listo' })
    expect(conexiones).toEqual([true, false])
  })

  it('límite · sin ningún marco por un minuto se da por caído', async () => {
    const { s, socket } = await conectado()
    vigentes().at(-1)!.f()
    expect(socket.cierre).toBe(4000)
    expect(s.estado()).toBe('reintentando')
  })

  it('inválido · 403 al pedir boleto: no insiste; 503: reintenta con espera creciente', async () => {
    const http = configurar(undefined, [AvisosDeSoporte])
    const s = TestBed.inject(AvisosDeSoporte)
    s.iniciar()
    for (const ms of [500, 1000, 2000]) {
      http.expectOne(BOLETO).flush({}, { status: 503, statusText: 'x' })
      await tic()
      expect(vigentes().at(-1)!.ms).toBe(ms)
      vigentes().at(-1)!.f()
    }
    http.expectOne(BOLETO).flush({}, { status: 403, statusText: 'x' })
    await tic()
    expect(s.estado()).toBe('apagado')
    http.verify()
  })

  it('al salir de la pantalla cierra el socket y no reintenta', async () => {
    const { s, socket } = await conectado()
    s.detener()
    expect(socket.cierre).toBe(1000)
    expect(vigentes()).toHaveLength(0)
  })
})
