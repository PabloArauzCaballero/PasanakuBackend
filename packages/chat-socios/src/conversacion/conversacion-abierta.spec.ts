import { TestBed } from '@angular/core/testing'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { boton, dialogoAbierto, escribir, estable, pulsar, texto } from '../../pruebas/dom'
import type { Escenario } from '../doble/backend-doble'
import { proveerDoble, type Doble } from '../doble/proveer-doble'
import { ConversacionDatos } from '../dominio/conversacion-datos'
import { ConversacionAbierta } from './conversacion-abierta'

/** Contra el DOBLE declarado de L1 (regla 65): nada de esto se verificó contra TEST. */
function preparar(escenario: Escenario = 'correcto', antes?: (d: Doble) => void) {
  const doble = proveerDoble(escenario)
  antes?.(doble)
  TestBed.configureTestingModule({ providers: [...doble.proveedores, ConversacionDatos] })
  const fixture = TestBed.createComponent(ConversacionAbierta)
  fixture.componentRef.setInput('nombreCliente', 'Ana R.')
  const id = doble.backend.conversaciones[0]!.conversacionId
  fixture.debugElement.injector.get(ConversacionDatos).abrir(id)
  return { fixture, doble, id, raiz: fixture.nativeElement as HTMLElement }
}

async function abrir(escenario: Escenario = 'correcto', antes?: (d: Doble) => void) {
  const r = preparar(escenario, antes)
  await estable()
  return r
}

afterEach(() => vi.restoreAllMocks())

describe('ConversacionAbierta · cuatro estados contra el doble', () => {
  it('cargando · esqueleto antes de que lleguen los mensajes', () => {
    const { fixture } = preparar()
    fixture.detectChanges()
    expect(fixture.nativeElement.querySelector('ap-esqueleto[etiqueta="Cargando mensajes"]')).not.toBeNull()
  })

  it('correcto · los seis tipos: texto, foto con alt, audio con duración, mapa, borrado y reacciones', async () => {
    const { raiz } = await abrir()
    const t = texto(raiz)
    expect(t).toContain('¿tienen el aporte semanal disponible')
    expect(raiz.querySelector('img')?.getAttribute('alt')).toBe('Foto: Así es el local')
    expect(raiz.querySelector('audio')?.getAttribute('aria-label')).toBe('Mensaje de voz de 14 segundos')
    const mapa = raiz.querySelector('a.mapa') as HTMLAnchorElement
    expect(mapa.href).toBe('https://www.google.com/maps/search/?api=1&query=-16.5%2C-68.15')
    expect(mapa.rel).toContain('noopener')
    expect(t).toContain('Borraste este mensaje')
    expect(t).toContain('Gracias: 1, tuya')
    expect(t).toContain('Visto')
  })

  it('correcto · al abrir avanza la lectura hasta el último mensaje cargado, una sola vez', async () => {
    const { doble } = await abrir()
    expect(doble.backend.llamadas.filter((l) => l.endsWith('/lectura'))).toHaveLength(1)
  })

  it('correcto · foto y audio: pide los bytes al servicio una sola vez, los muestra desde el navegador y los suelta al cerrar', async () => {
    const soltar = vi.spyOn(URL, 'revokeObjectURL')
    const { raiz, doble, fixture } = await abrir()
    const pedidos = () => doble.backend.llamadas.filter((l) => l.includes('/adjuntos/'))
    expect(pedidos()).toHaveLength(2)
    expect(pedidos().every((l) => l.endsWith('/contenido'))).toBe(true)
    const foto = raiz.querySelector('img')!.src
    expect(foto).toMatch(/^blob:/)
    expect(raiz.querySelector('audio')!.src).toMatch(/^blob:/)
    fixture.debugElement.injector.get(ConversacionDatos).recargar()
    await estable()
    expect(pedidos()).toHaveLength(2)
    fixture.debugElement.injector.get(ConversacionDatos).abrir(null)
    expect(soltar).toHaveBeenCalledWith(foto)
  })

  it('inválido · si el servicio no entrega un adjunto, lo dice; no se queda «cargando» ni insiste solo', async () => {
    const { raiz, doble } = await abrir('correcto', (d) => d.backend.fallas.add('adjunto'))
    expect(texto(raiz)).toContain('La foto no se pudo mostrar')
    expect(texto(raiz)).toContain('El mensaje de voz no se pudo abrir')
    expect(texto(raiz)).not.toContain('Cargando')
    expect(doble.backend.llamadas.filter((l) => l.includes('/adjuntos/'))).toHaveLength(2)
  })

  it('correcto · un aviso del sistema se anuncia como «Aviso», no como mensaje de la persona', async () => {
    const { raiz } = await abrir('correcto', (d) => {
      const id = d.backend.conversaciones[0]!.conversacionId
      d.backend.mensajes.set(id, [{ ...d.backend.mensajes.get(id)![0]!, tipo: 'SISTEMA', esMio: false }])
    })
    expect(raiz.querySelector('article')?.getAttribute('aria-label')).toMatch(/^Aviso, /)
  })

  it('límite · conversación sin mensajes orienta a escribir el primero', async () => {
    const { raiz } = await abrir('correcto', (d) => d.backend.mensajes.set(d.backend.conversaciones[0]!.conversacionId, []))
    expect(texto(raiz)).toContain('Todavía no hay mensajes')
    expect(texto(raiz)).toContain('Escribile a Ana R.')
  })

  it('inválido · red caída al leer: error accionable y el reintento vuelve a pedir los mensajes', async () => {
    const { raiz, doble } = await abrir('correcto', (d) => d.backend.fallas.add('leerMensajes'))
    expect(texto(raiz)).toContain('No se pudieron cargar los mensajes.')
    expect(texto(raiz)).not.toContain('HTTP')
    doble.backend.fallas.delete('leerMensajes')
    await pulsar(raiz, 'Volver a intentar')
    expect(texto(raiz)).toContain('Perfecto, paso mañana a las 10.')
  })
})

describe('ConversacionAbierta · enviar sin perder lo escrito', () => {
  it('correcto · enviar agrega el mensaje y vacía el campo', async () => {
    const { raiz, doble, id } = await abrir()
    const campo = await escribir(raiz, 'Mensaje', 'Te espero a las 10')
    await pulsar(raiz, 'Enviar')
    expect(doble.backend.mensajes.get(id)!.at(-1)?.texto).toBe('Te espero a las 10')
    expect(texto(raiz)).toContain('Te espero a las 10')
    expect(campo.value).toBe('')
  })

  it('límite · campo vacío o solo espacios: «Enviar» deshabilitado', async () => {
    const { raiz } = await abrir()
    await escribir(raiz, 'Mensaje', '   ')
    expect(boton(raiz, 'Enviar').disabled).toBe(true)
  })

  it('inválido · red caída al enviar: error en el campo, texto intacto, y el reintento reusa el idCliente (sin duplicar)', async () => {
    const uuid = vi.spyOn(crypto, 'randomUUID')
    const { raiz, doble, id } = await abrir()
    const antes = doble.backend.mensajes.get(id)!.length
    doble.backend.fallas.add('enviar')
    const campo = await escribir(raiz, 'Mensaje', 'Hola de nuevo')
    await pulsar(raiz, 'Enviar')
    expect(campo.getAttribute('aria-invalid')).toBe('true')
    expect(texto(raiz.querySelector('[role="alert"]')!)).toContain('Sin conexión con el servidor')
    expect(campo.value).toBe('Hola de nuevo')
    doble.backend.fallas.delete('enviar')
    await pulsar(raiz, 'Enviar')
    expect(uuid).toHaveBeenCalledTimes(1)
    expect(doble.backend.mensajes.get(id)!.length).toBe(antes + 1)
  })

  it('inválido · el cliente bloqueó: no hay campo, se dice por qué y no se ofrece desbloquear', async () => {
    const { raiz } = await abrir('correcto', (d) => (d.backend.conversaciones[0]!.bloqueadaPorElOtroLado = true))
    expect(texto(raiz)).toContain('El cliente bloqueó esta conversación: no se pueden enviar mensajes.')
    expect(raiz.querySelector('textarea')).toBeNull()
    expect(() => boton(raiz, 'Desbloquear')).toThrow()
  })
})

describe('ConversacionAbierta · reaccionar, borrar, bloquear y preferencias', () => {
  it('reaccionar: el selector marca con aria-pressed y «Me gusta» se envía al servidor', async () => {
    const { raiz, doble } = await abrir()
    await pulsar(raiz, 'Acciones del mensaje de las')
    await pulsar(raiz, 'Reaccionar al mensaje de las')
    expect(boton(raiz, 'Me gusta').getAttribute('aria-pressed')).toBe('false')
    await pulsar(raiz, 'Me gusta')
    expect(doble.backend.llamadas.some((l) => l.startsWith('PUT') && l.endsWith('/reaccion'))).toBe(true)
  })

  it('borrar un mensaje propio para todos deja solo el rastro', async () => {
    const { raiz, doble, id } = await abrir()
    const propio = doble.backend.mensajes.get(id)![1]!
    const acciones = [...raiz.querySelectorAll('button')].filter((b) => texto(b).includes('Acciones del mensaje de las'))
    acciones[1]!.click()
    await estable()
    const botones = [...raiz.querySelectorAll('button')].filter((b) => texto(b).includes('Borrar el mensaje de las'))
    expect(botones).toHaveLength(1)
    botones[0]!.click()
    await estable()
    const dialogo = dialogoAbierto(raiz)!
    expect(texto(dialogo)).toContain('Para todos')
    ;(dialogo.querySelector('input[value="PARA_TODOS"]') as HTMLInputElement).click()
    await estable()
    await pulsar(dialogo, 'Borrar')
    expect(propio.estado).toBe('BORRADO_PARA_TODOS')
    expect(texto(raiz)).toContain('Mensaje borrado para todos.')
  })

  it('en un mensaje ajeno solo se ofrece «Solo para mí»', async () => {
    const { raiz } = await abrir()
    await pulsar(raiz, 'Acciones del mensaje de las')
    await pulsar(raiz, 'Borrar el mensaje de las')
    expect(texto(dialogoAbierto(raiz)!)).not.toContain('Para todos')
  })

  it('bloquear pide confirmación y, al confirmar, la barra explica cómo volver a escribir', async () => {
    const { raiz, doble } = await abrir()
    await pulsar(raiz, 'Bloquear')
    expect(doble.backend.conversaciones[0]!.bloqueadaPorMi).toBe(false)
    await pulsar(dialogoAbierto(raiz)!, 'Bloquear')
    expect(doble.backend.conversaciones[0]!.bloqueadaPorMi).toBe(true)
    expect(texto(raiz)).toContain('Bloqueaste a Ana R.')
    expect(texto(raiz)).toContain('Desbloqueala desde las opciones')
  })

  it('apagar el visto llega al servidor; si la red falla, se avisa sin texto crudo', async () => {
    const { raiz, doble } = await abrir()
    ;(raiz.querySelector('button[role="switch"]') as HTMLButtonElement).click()
    await estable()
    expect(doble.backend.conversaciones[0]!.silencio?.vistoDesactivado).toBe(true)
    doble.backend.fallas.add('preferencias')
    ;(raiz.querySelector('button[role="switch"]') as HTMLButtonElement).click()
    await estable()
    expect(texto(raiz)).toContain('Sin conexión con el servidor. Revisá tu conexión y volvé a intentar.')
  })
})
