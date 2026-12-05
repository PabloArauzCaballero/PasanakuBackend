import { ApplicationRef } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import type { Escenario } from '../doble/backend-doble'
import { uuid } from '../doble/datos-sinteticos'
import { proveerDoble } from '../doble/proveer-doble'
import { ConversacionDatos } from './conversacion-datos'

async function abierta(escenario: Escenario = 'correcto') {
  const doble = proveerDoble(escenario)
  TestBed.configureTestingModule({ providers: [...doble.proveedores, ConversacionDatos] })
  const datos = TestBed.inject(ConversacionDatos)
  const estable = () => TestBed.inject(ApplicationRef).whenStable()
  datos.abrir(uuid('c0', 1))
  await estable()
  return { doble, datos, estable }
}

describe('ConversacionDatos · contra el doble de L1', () => {
  it('correcto · carga la conversación y sus mensajes en orden de secuencia', async () => {
    const { datos } = await abierta()
    expect(datos.conversacion.value()?.nombreCliente).toBe('Ana R.')
    expect(datos.mensajes().map((m) => m.secuencia)).toEqual([1, 2, 3, 4, 5, 6, 7])
  })

  it('enviar es idempotente por idCliente: el reintento no crea un segundo mensaje', async () => {
    const { datos } = await abierta()
    const id = '11111111-1111-4111-8111-111111111111'
    const a = await datos.enviar({ tipo: 'TEXTO', texto: 'Hola' }, id)
    const b = await datos.enviar({ tipo: 'TEXTO', texto: 'Hola' }, id)
    expect(a.ok && b.ok && a.valor.mensajeId === b.valor.mensajeId).toBe(true)
    expect(datos.mensajes().filter((m) => m.idCliente === id)).toHaveLength(1)
  })

  it('inválido · conversación bloqueada: enviar devuelve AP-CU151-01', async () => {
    const { datos } = await abierta()
    await datos.bloquear(true)
    const r = await datos.enviar({ tipo: 'TEXTO', texto: 'Hola' }, '22222222-2222-4222-8222-222222222222')
    expect(r.ok === false && r.codigo).toBe('AP-CU151-01')
    expect(datos.conversacion.value()?.bloqueadaPorMi).toBe(true)
  })

  it('aplica MENSAJE_NUEVO en vivo sin duplicar si llega dos veces', async () => {
    const { datos } = await abierta()
    const mensaje = { ...datos.mensajes()[0]!, mensajeId: uuid('ee', 999), secuencia: 8, version: 8, texto: 'en vivo' }
    const evento = { conversacionId: uuid('c0', 1), version: 8, tipoEvento: 'MENSAJE_NUEVO' as const, mensaje, ocurridoEn: '2026-12-05T14:40:00Z' }
    datos.aplicar(evento)
    datos.aplicar(evento)
    expect(datos.mensajes().filter((m) => m.texto === 'en vivo')).toHaveLength(1)
  })

  it('VISTO del otro lado marca como vistos los propios hasta la secuencia', async () => {
    const { datos } = await abierta()
    const propio = await datos.enviar({ tipo: 'TEXTO', texto: 'nuevo' }, '33333333-3333-4333-8333-333333333333')
    const sec = propio.ok ? propio.valor.secuencia : 0
    datos.aplicar({ conversacionId: uuid('c0', 1), version: 9, tipoEvento: 'VISTO', datos: { lado: 'CLIENTE', hastaSecuencia: sec }, ocurridoEn: '2026-12-05T14:41:00Z' })
    expect(datos.mensajes().find((m) => m.secuencia === sec)?.visto).toBe(true)
  })

  it('un evento de OTRA conversación no toca la abierta', async () => {
    const { datos } = await abierta()
    const antes = datos.mensajes()
    datos.aplicar({ conversacionId: uuid('c0', 2), version: 99, tipoEvento: 'MENSAJE_BORRADO', ocurridoEn: '2026-12-05T14:41:00Z' })
    expect(datos.mensajes()).toBe(antes)
  })

  it('reaccionar, quitar la reacción, borrar para todos y silenciar', async () => {
    const { datos, estable } = await abierta()
    const id = datos.mensajes()[0]!.mensajeId
    await datos.reaccionar(id, 'ME_ENCANTA')
    expect(datos.mensajes()[0]?.reacciones).toEqual([{ reaccion: 'ME_ENCANTA', cantidad: 1, mia: true }])
    await datos.reaccionar(id, null)
    await datos.borrar(datos.mensajes()[1]!.mensajeId, 'PARA_TODOS')
    await estable()
    expect(datos.mensajes()[0]?.reacciones).toEqual([])
    expect(datos.mensajes()[1]?.estado).toBe('BORRADO_PARA_TODOS')
    await datos.preferencias({ silencio: 'OCHO_HORAS' })
    expect(datos.conversacion.value()?.silencio?.silencio).toBe('OCHO_HORAS')
  })

  it('inválido · red caída: la conversación queda en error', async () => {
    const { datos } = await abierta('caida')
    expect(datos.conversacion.error()).toBeTruthy()
  })
})
