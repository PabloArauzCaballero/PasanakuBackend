import { TestBed } from '@angular/core/testing'
import { describe, expect, it, vi } from 'vitest'
import { boton, elegirOpcion, escribir, estable, pulsar, texto } from '../../pruebas/dom'
import { conversacionesSinteticas, uuid } from '../doble/datos-sinteticos'
import { proveerDoble, type Doble } from '../doble/proveer-doble'
import { BandejaDelSocioComponent } from './bandeja-del-socio'

/**
 * Regresiones de la revisión R0 del PR #633 (veredicto `veredictos/R0-633.md`, hallazgos 1, 2, 3, 4 y 6) y de R1 (N1, caso S7).
 * Cada caso reproduce la sonda de la revisora. Todo contra el DOBLE declarado de L1/L2 (regla 65).
 */
async function montarCon(prep?: (d: Doble) => void) {
  const doble = proveerDoble('correcto', { responderListo: true, abrirSolo: true })
  prep?.(doble)
  TestBed.configureTestingModule({ providers: doble.proveedores })
  const fixture = TestBed.createComponent(BandejaDelSocioComponent)
  await estable()
  return { fixture, doble, raiz: fixture.nativeElement as HTMLElement }
}

const campoDeMensaje = (raiz: Element) => raiz.querySelector('ap-chat-conversacion-abierta textarea') as HTMLTextAreaElement | null
const filas = (raiz: Element) => raiz.querySelectorAll('ap-chat-lista-de-conversaciones li').length

describe('Bandeja · regresiones R0 contra el doble', () => {
  it('S1 · mover la conversación abierta fuera de la carpeta filtrada conserva la conversación y el borrador', async () => {
    const { raiz } = await montarCon()
    await pulsar(raiz, 'Pedidos')
    await pulsar(raiz, 'Ana R.')
    await escribir(raiz, 'Mensaje', 'borrador importante')
    await pulsar(raiz, 'Mover la conversación con Ana R.')
    await elegirOpcion(raiz, 'Carpeta destino', 'Reclamos')
    await pulsar(raiz.querySelector('dialog[open]')!, 'Mover')
    expect(campoDeMensaje(raiz)?.value).toBe('borrador importante')
    expect(texto(raiz.querySelector('.conversacion')!)).toContain('Ana R.')
  })

  it('S1 · en el teléfono, tras mover la abierta fuera del filtro sigue estando «Volver a la bandeja» (sin callejón)', async () => {
    // jsdom no mide: un ResizeObserver de prueba informa un ancho de teléfono (320 px).
    vi.stubGlobal('ResizeObserver', class {
      constructor(private readonly cb: ResizeObserverCallback) {}
      observe(): void { this.cb([{ contentRect: { width: 320 } } as ResizeObserverEntry], this as unknown as ResizeObserver) }
      disconnect(): void {}
      unobserve(): void {}
    })
    try {
      const { raiz } = await montarCon()
      expect(raiz.classList.contains('d-telefono')).toBe(true)
      await pulsar(raiz, 'Pedidos')
      await pulsar(raiz, 'Ana R.')
      await escribir(raiz, 'Mensaje', 'borrador importante')
      await pulsar(raiz, 'Mover la conversación con Ana R.')
      await elegirOpcion(raiz, 'Carpeta destino', 'Reclamos')
      await pulsar(raiz.querySelector('dialog[open]')!, 'Mover')
      expect(campoDeMensaje(raiz)?.value).toBe('borrador importante')
      await pulsar(raiz, 'Volver a la bandeja')
      expect(raiz.querySelector('.bandeja')!.classList.contains('con-conversacion')).toBe(false)
      await pulsar(raiz, 'Todas')
      await pulsar(raiz, 'Ana R.')
      expect(campoDeMensaje(raiz)?.value).toBe('borrador importante')
    } finally {
      vi.unstubAllGlobals()
    }
  })

  it('S1 · con «Solo sin leer», leer la conversación abierta no la cierra ni pierde el borrador', async () => {
    const { raiz, doble } = await montarCon()
    await pulsar(raiz, 'Solo sin leer')
    await pulsar(raiz, 'Ana R.')
    await escribir(raiz, 'Mensaje', 'borrador importante')
    // El servidor ya la cuenta como leída: en la relectura deja de estar en el filtro.
    doble.backend.conversaciones[0]!.noLeidos = 0
    await pulsar(raiz, 'Solo sin leer')
    await pulsar(raiz, 'Solo sin leer')
    expect(campoDeMensaje(raiz)?.value).toBe('borrador importante')
  })

  it('S1 · volver a la bandeja y reabrir la misma conversación recupera su borrador; otra conversación no lo arrastra', async () => {
    const { raiz } = await montarCon()
    await pulsar(raiz, 'Ana R.')
    await escribir(raiz, 'Mensaje', 'para Ana')
    await pulsar(raiz, 'Luis M.')
    expect(campoDeMensaje(raiz)?.value).toBe('')
    await pulsar(raiz, 'Ana R.')
    expect(campoDeMensaje(raiz)?.value).toBe('para Ana')
  })

  it('S2 · un fallo al RE-leer la bandeja no tira la lista ni la conversación abierta y ofrece reintentar', async () => {
    const { raiz, doble } = await montarCon()
    await pulsar(raiz, 'Ana R.')
    await escribir(raiz, 'Mensaje', 'borrador importante')
    doble.backend.fallas.add('leerBandeja')
    const otra = doble.backend.conversaciones[1]!
    doble.sockets.ultimo().recibir({ tipo: 'evento', conversacionId: otra.conversacionId, version: otra.ultimaVersion + 1, tipoEvento: 'MENSAJE_BORRADO', mensajeId: uuid('ee', 1), datos: {}, ocurridoEn: new Date().toISOString() })
    await estable()
    expect(filas(raiz)).toBe(4)
    expect(campoDeMensaje(raiz)?.value).toBe('borrador importante')
    expect(texto(raiz)).toContain('No se pudo actualizar la bandeja')
    doble.backend.fallas.delete('leerBandeja')
    await pulsar(raiz, 'Volver a intentar')
    expect(texto(raiz)).not.toContain('No se pudo actualizar la bandeja')
    expect(filas(raiz)).toBe(4)
  })

  it('S2 · si la PRIMERA lectura falla, sí se ve el estado de error con reintento', async () => {
    const { raiz, doble } = await montarCon((d) => d.backend.fallas.add('leerBandeja'))
    expect(texto(raiz)).toContain('No se pudieron cargar los chats.')
    doble.backend.fallas.delete('leerBandeja')
    await pulsar(raiz, 'Volver a intentar')
    expect(filas(raiz)).toBe(4)
  })

  it('S3 · límite: 230 conversaciones se alcanzan de a 50 con «Cargar más conversaciones»', async () => {
    const { raiz, doble } = await montarCon((d) => d.backend.conversaciones.push(...conversacionesSinteticas(230).slice(4).map((c, i) => ({ ...c, conversacionId: uuid('c1', i + 1), nombreCliente: `Cliente sintético ${i + 5}` }))))
    expect(filas(raiz)).toBe(50)
    for (const esperado of [100, 150, 200, 230]) {
      await pulsar(raiz, 'Cargar más conversaciones')
      expect(filas(raiz)).toBe(esperado)
    }
    expect(texto(raiz)).not.toContain('Cargar más conversaciones')
    expect(doble.backend.llamadas.filter((l) => l.includes('/bandeja')).every((l) => l.includes('limite=50'))).toBe(true)
    expect(new Set([...raiz.querySelectorAll('ap-chat-lista-de-conversaciones .nombre')].map((n) => n.textContent)).size).toBe(230)
  })

  it('S3 · cambiar de carpeta reinicia la acumulación de páginas', async () => {
    const { raiz } = await montarCon((d) => d.backend.conversaciones.push(...conversacionesSinteticas(120).slice(4).map((c, i) => ({ ...c, conversacionId: uuid('c1', i + 1) }))))
    await pulsar(raiz, 'Cargar más conversaciones')
    expect(filas(raiz)).toBe(100)
    await pulsar(raiz, 'Sin carpeta')
    expect(filas(raiz)).toBe(50)
  })

  it('S5 · un mensaje llegado durante el corte del socket aparece en el hilo abierto tras reconectar', async () => {
    const { raiz, doble } = await montarCon()
    await pulsar(raiz, 'Ana R.')
    const ana = doble.backend.conversaciones[0]!
    doble.sockets.ultimo().cerrar(1006)
    await estable()
    const lista = doble.backend.mensajes.get(ana.conversacionId)!
    lista.push({ ...lista[0]!, mensajeId: uuid('ee', 7777), secuencia: 8, version: 8, texto: 'MENSAJE DURANTE EL CORTE' })
    ana.ultimaSecuencia = 8
    ana.ultimaVersion = 8
    ana.ultimoMensaje = lista[lista.length - 1]!
    await pulsar(raiz, 'Solo sin leer')
    await pulsar(raiz, 'Solo sin leer')
    doble.programador.correr()
    await estable()
    expect(texto(raiz.querySelector('ap-chat-conversacion-abierta')!)).toContain('MENSAJE DURANTE EL CORTE')
  })

  it('S6 · el servidor guardó el mensaje y la respuesta se perdió: al llegar el evento con el mismo idCliente se limpian borrador y error', async () => {
    const { raiz, doble } = await montarCon()
    await pulsar(raiz, 'Ana R.')
    await escribir(raiz, 'Mensaje', 'hola, llegó?')
    doble.backend.fallas.add('enviarPersisteYCae')
    await pulsar(raiz, 'Enviar')
    expect(texto(raiz.querySelector('ap-chat-barra-de-composicion')!)).toContain('Sin conexión')
    const ana = doble.backend.conversaciones[0]!
    const guardado = doble.backend.mensajes.get(ana.conversacionId)!.at(-1)!
    expect(guardado.texto).toBe('hola, llegó?')
    doble.sockets.ultimo().recibir({ tipo: 'evento', conversacionId: ana.conversacionId, version: guardado.version, tipoEvento: 'MENSAJE_NUEVO', mensajeId: guardado.mensajeId, mensaje: guardado, datos: {}, ocurridoEn: new Date().toISOString() })
    await estable()
    expect(campoDeMensaje(raiz)?.value).toBe('')
    expect(texto(raiz.querySelector('ap-chat-barra-de-composicion')!)).not.toContain('Sin conexión')
    expect(boton(raiz, 'Enviar').disabled).toBe(true)
  })

  it('S7 · (R1 · N1) envío guardado con la respuesta perdida, la persona EDITA el texto y después llega el evento: lo editado se conserva', async () => {
    const { raiz, doble } = await montarCon()
    await pulsar(raiz, 'Ana R.')
    await escribir(raiz, 'Mensaje', 'hola, llegó?')
    doble.backend.fallas.add('enviarPersisteYCae')
    await pulsar(raiz, 'Enviar')
    expect(texto(raiz.querySelector('ap-chat-barra-de-composicion')!)).toContain('Sin conexión')
    await escribir(raiz, 'Mensaje', 'otra cosa distinta')
    const ana = doble.backend.conversaciones[0]!
    const guardado = doble.backend.mensajes.get(ana.conversacionId)!.at(-1)!
    doble.sockets.ultimo().recibir({ tipo: 'evento', conversacionId: ana.conversacionId, version: guardado.version, tipoEvento: 'MENSAJE_NUEVO', mensajeId: guardado.mensajeId, mensaje: guardado, datos: {}, ocurridoEn: new Date().toISOString() })
    await estable()
    expect(campoDeMensaje(raiz)?.value).toBe('otra cosa distinta')
    expect(texto(raiz.querySelector('ap-chat-barra-de-composicion')!)).not.toContain('Sin conexión')
    expect(boton(raiz, 'Enviar').disabled).toBe(false)
  })
})
