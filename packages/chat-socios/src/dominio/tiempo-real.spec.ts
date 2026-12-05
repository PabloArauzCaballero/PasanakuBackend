import { ApplicationRef } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { uuid } from '../doble/datos-sinteticos'
import { proveerDoble } from '../doble/proveer-doble'
import { BandejaDatos } from './bandeja-datos'
import { ConversacionDatos } from './conversacion-datos'
import type { EventoDeConversacion } from './modelo'
import { SocketDeChat } from './socket-de-chat'
import { TiempoRealDeBandeja } from './tiempo-real'

const C1 = uuid('c0', 1)
const evento = (version: number, tipoEvento: EventoDeConversacion['tipoEvento'] = 'MENSAJE_BORRADO'): EventoDeConversacion => ({ conversacionId: C1, version, tipoEvento, ocurridoEn: '2026-12-05T14:40:00Z' })

async function montar() {
  const doble = proveerDoble('correcto', { responderListo: true })
  TestBed.configureTestingModule({ providers: [...doble.proveedores, SocketDeChat, BandejaDatos, ConversacionDatos, TiempoRealDeBandeja] })
  const tr = TestBed.inject(TiempoRealDeBandeja)
  TestBed.inject(ConversacionDatos).abrir(C1)
  await TestBed.inject(ApplicationRef).whenStable()
  tr.conocer([{ conversacionId: C1, ultimaVersion: 7 }])
  doble.backend.llamadas.length = 0
  return { doble, tr }
}

describe('TiempoRealDeBandeja · regla de versión de aportaya.chat.v1', () => {
  it('correcto · aplica local + 1 y avanza la versión', async () => {
    const { tr } = await montar()
    await tr.recibir(evento(8))
    expect(tr.registro.local(C1)).toBe(8)
  })

  it('límite · un evento repetido no hace nada (ni una llamada)', async () => {
    const { tr, doble } = await montar()
    await tr.recibir(evento(7))
    expect(doble.backend.llamadas).toEqual([])
    expect(tr.registro.local(C1)).toBe(7)
  })

  it('límite · versión con hueco: pide los eventos desde la versión local antes de aplicar', async () => {
    const { tr, doble } = await montar()
    await tr.recibir(evento(10))
    expect(doble.backend.llamadas[0]).toBe(`GET /${C1}/eventos?desdeVersion=7`)
    // El doble devuelve un feed vacío: el hueco sigue abierto y la 10 NO se aplica a ciegas.
    expect(tr.registro.local(C1)).toBe(7)
  })

  it('límite · la relectura trae la abierta más adelante: pide el hueco y aplica, nunca sube la versión a ciegas (R0 · 1)', async () => {
    const { tr, doble } = await montar()
    const lista = doble.backend.mensajes.get(C1)!
    lista.push({ ...lista[0]!, mensajeId: uuid('ee', 7778), secuencia: 8, version: 8, texto: 'nuevo' })
    doble.backend.conversaciones[0]!.ultimaVersion = 8
    tr.conocer([{ conversacionId: C1, ultimaVersion: 8 }])
    await TestBed.inject(ApplicationRef).whenStable()
    expect(doble.backend.llamadas[0]).toBe(`GET /${C1}/eventos?desdeVersion=7`)
    expect(tr.registro.local(C1)).toBe(8)
    expect(TestBed.inject(ConversacionDatos).mensajes().some((m) => m.texto === 'nuevo')).toBe(true)
  })

  it('correcto · la relectura de una conversación NO abierta solo avanza la versión; una desconocida se siembra', async () => {
    const { tr, doble } = await montar()
    const C2 = uuid('c0', 2)
    tr.conocer([{ conversacionId: C2, ultimaVersion: 7 }])
    tr.conocer([{ conversacionId: C2, ultimaVersion: 9 }])
    expect(tr.registro.local(C2)).toBe(9)
    expect(doble.backend.llamadas).toEqual([])
  })

  it('reanudar al conectar manda la versión local de cada conversación conocida', async () => {
    const { tr, doble } = await montar()
    tr.iniciar()
    await new Promise((r) => setTimeout(r, 0))
    doble.sockets.ultimo().abrir()
    expect(doble.sockets.ultimo().enviados[0]?.['reanudar']).toEqual([{ conversacionId: C1, version: 7 }])
    expect(tr.estado()).toBe('EN_VIVO')
    tr.detener()
  })

  it('inválido · cierre 4403: vuelve a pedir la bandeja por REST y no reabre el socket', async () => {
    const { tr, doble } = await montar()
    tr.iniciar()
    await new Promise((r) => setTimeout(r, 0))
    doble.sockets.ultimo().abrir()
    doble.backend.llamadas.length = 0
    doble.sockets.ultimo().cerrar(4403)
    await new Promise((r) => setTimeout(r, 0))
    expect(tr.estado()).toBe('SIN_ACCESO')
    expect(doble.backend.llamadas.some((l) => l.endsWith('/bandeja?limite=50'))).toBe(true)
    expect(doble.backend.llamadas).not.toContain('POST /tiempo-real/boletos')
    expect(doble.sockets.sockets).toHaveLength(1)
  })
})
