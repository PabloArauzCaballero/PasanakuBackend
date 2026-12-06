import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { proveerDoble, type Doble } from '../doble/proveer-doble'
import { SocketDeChat, SUBPROTOCOLO, type Aviso } from './socket-de-chat'

const esperarMicrotareas = () => new Promise((r) => setTimeout(r, 0))

describe('SocketDeChat · autómata contra el doble de L2', () => {
  let doble: Doble
  let socket: SocketDeChat

  async function conectado(reanudar = [{ conversacionId: 'c1', version: 40 }]) {
    socket.conectar(() => reanudar)
    await esperarMicrotareas()
    const s = doble.sockets.ultimo()
    s.abrir()
    return s
  }

  beforeEach(() => {
    doble = proveerDoble()
    TestBed.configureTestingModule({ providers: [...doble.proveedores, SocketDeChat] })
    socket = TestBed.inject(SocketDeChat)
  })

  it('pide el boleto por POST y lo manda en el PRIMER marco, nunca en la URL', async () => {
    const s = await conectado()
    expect(doble.backend.llamadas).toContain('POST /tiempo-real/boletos')
    expect(s.url).toBe('wss://portal.ejemplo/api/v1/conversaciones/tiempo-real')
    expect(s.url).not.toContain('b'.repeat(43))
    expect(s.subprotocolo).toBe(SUBPROTOCOLO)
    expect(s.enviados[0]).toEqual({ tipo: 'autenticar', boleto: 'b'.repeat(43), reanudar: [{ conversacionId: 'c1', version: 40 }] })
  })

  it('queda EN_VIVO con `listo` y contesta el latido con el mismo n', async () => {
    const s = await conectado()
    s.recibir({ tipo: 'listo', usuarioId: 'u', servidor: SUBPROTOCOLO })
    s.recibir({ tipo: 'ping', n: 12 })
    expect(socket.estado()).toBe('EN_VIVO')
    expect(s.enviados[1]).toEqual({ tipo: 'pong', n: 12 })
  })

  it('entrega los eventos sin el campo `tipo` del marco', async () => {
    const avisos: Aviso[] = []
    socket.avisos.subscribe((a) => avisos.push(a))
    const s = await conectado()
    s.recibir({ tipo: 'evento', conversacionId: 'c1', version: 41, tipoEvento: 'MENSAJE_NUEVO', ocurridoEn: '2026-12-05T14:32:00Z' })
    expect(avisos).toEqual([{ tipo: 'evento', evento: { conversacionId: 'c1', version: 41, tipoEvento: 'MENSAJE_NUEVO', ocurridoEn: '2026-12-05T14:32:00Z' } }])
  })

  it('inválido · cierre 4401: pide un boleto NUEVO de inmediato', async () => {
    const s = await conectado()
    s.cerrar(4401)
    await esperarMicrotareas()
    expect(doble.backend.llamadas.filter((l) => l === 'POST /tiempo-real/boletos')).toHaveLength(2)
    expect(doble.sockets.sockets).toHaveLength(2)
  })

  it('inválido · cierre 1002 (subprotocolo): no reconecta y queda INCOMPATIBLE', async () => {
    const s = await conectado()
    s.cerrar(1002)
    await esperarMicrotareas()
    expect(socket.estado()).toBe('INCOMPATIBLE')
    expect(doble.programador.esperas).toHaveLength(0)
    expect(doble.sockets.sockets).toHaveLength(1)
  })

  it('inválido · cierre 4403 (sin acceso vigente): no reconecta, queda SIN_ACCESO y avisa', async () => {
    const avisos: Aviso[] = []
    socket.avisos.subscribe((a) => avisos.push(a))
    const s = await conectado()
    s.cerrar(4403)
    await esperarMicrotareas()
    expect(socket.estado()).toBe('SIN_ACCESO')
    expect(avisos).toEqual([{ tipo: 'sinAcceso' }])
    expect(doble.programador.esperas).toHaveLength(0)
    expect(doble.sockets.sockets).toHaveLength(1)
    socket.desconectar()
    expect(socket.estado()).toBe('SIN_ACCESO')
  })

  it('red caída (1011): espera con backoff y reconecta con boleto nuevo y la reanudación vigente', async () => {
    let version = 40
    const s = await conectado()
    s.recibir({ tipo: 'listo' })
    version = 45
    socket.conectar(() => [{ conversacionId: 'c1', version }])
    s.cerrar(1011)
    expect(socket.estado()).toBe('ESPERANDO_REINTENTO')
    expect(doble.programador.esperas[0]?.ms).toBe(500)
    doble.programador.correr()
    await esperarMicrotareas()
    const s2 = doble.sockets.ultimo()
    s2.abrir()
    expect(s2.enviados[0]?.['reanudar']).toEqual([{ conversacionId: 'c1', version: 45 }])
  })

  it('límite · el backoff crece hasta 30 s con jitter y nunca baja de 0,5 s', () => {
    doble.programador.valorDeAzar = 0
    expect(socket.esperaPara(0)).toBe(500)
    doble.programador.valorDeAzar = 1
    expect(socket.esperaPara(3)).toBe(4000)
    expect(socket.esperaPara(20)).toBe(30_000)
  })

  it('desconectar cierra con 1000 y no programa reintentos', async () => {
    const s = await conectado()
    socket.desconectar()
    expect(s.cerradoPorCliente).toBe(1000)
    expect(socket.estado()).toBe('DESCONECTADO')
    expect(doble.programador.esperas).toHaveLength(0)
  })
})
