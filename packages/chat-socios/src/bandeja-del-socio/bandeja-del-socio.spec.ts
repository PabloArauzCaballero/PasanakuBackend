import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { boton, dialogoAbierto, elegirOpcion, escribir, estable, montar, pulsar, texto } from '../../pruebas/dom'
import { proveerDoble } from '../doble/proveer-doble'
import { BandejaDelSocioComponent } from './bandeja-del-socio'

/** Contra el DOBLE declarado de L1/L2 (regla 65): nada de esto se verificó contra TEST. */
describe('BandejaDelSocioComponent · cuatro estados contra el doble', () => {
  it('cargando · muestra el esqueleto antes de que llegue la bandeja', () => {
    TestBed.configureTestingModule({ providers: proveerDoble('correcto').proveedores })
    const fixture = TestBed.createComponent(BandejaDelSocioComponent)
    fixture.detectChanges()
    expect(fixture.nativeElement.querySelector('ap-esqueleto[etiqueta="Cargando conversaciones"]')).not.toBeNull()
  })

  it('correcto · carpetas con no leídas y la lista de conversaciones', async () => {
    const { raiz } = await montar(BandejaDelSocioComponent)
    expect(boton(raiz, 'Todas').getAttribute('aria-current')).toBe('true')
    expect(texto(boton(raiz, 'Pedidos'))).toContain('2 mensajes sin leer')
    expect(raiz.querySelectorAll('ap-chat-lista-de-conversaciones li')).toHaveLength(4)
    expect(texto(raiz)).toContain('Ana R.')
  })

  it('límite · bandeja vacía orienta (por qué y qué pasa después)', async () => {
    const { raiz } = await montar(BandejaDelSocioComponent, 'vacia')
    expect(texto(raiz)).toContain('Todavía no tenés chats')
    expect(texto(raiz)).toContain('Cuando un cliente te escriba desde el marketplace')
  })

  it('límite · carpeta vacía: vacío por filtro con «Ver todas» que lo quita', async () => {
    const { raiz } = await montar(BandejaDelSocioComponent)
    await pulsar(raiz, 'Mayoristas')
    expect(texto(raiz)).toContain('No hay conversaciones acá')
    await pulsar(raiz, 'Ver todas')
    expect(raiz.querySelectorAll('ap-chat-lista-de-conversaciones li')).toHaveLength(4)
  })

  it('límite · 30 carpetas: «Nueva carpeta» deshabilitado y dice por qué', async () => {
    const { raiz } = await montar(BandejaDelSocioComponent, 'tope')
    expect(boton(raiz, 'Nueva carpeta').disabled).toBe(true)
    expect(texto(raiz)).toContain('Llegaste a 30 carpetas')
  })

  it('inválido · miembro VENTAS (404): estado sin permiso que dice a quién pedir el rol, sin lista', async () => {
    const { raiz } = await montar(BandejaDelSocioComponent, 'ventas')
    expect(texto(raiz)).toContain('No podés ver los chats de este negocio')
    expect(texto(raiz)).toContain('Pedile ese rol')
    expect(raiz.querySelector('ap-chat-lista-de-conversaciones')).toBeNull()
  })

  it('inválido · red caída: error accionable con reintento que vuelve a pedir la bandeja', async () => {
    const { raiz, doble } = await montar(BandejaDelSocioComponent, 'caida')
    expect(texto(raiz)).toContain('No se pudieron cargar los chats.')
    expect(texto(raiz)).not.toContain('HTTP')
    const antes = doble.backend.llamadas.length
    await pulsar(raiz, 'Volver a intentar')
    expect(doble.backend.llamadas.length).toBeGreaterThan(antes)
  })
})

describe('BandejaDelSocioComponent · carpetas y «Mover a…»', () => {
  it('inválido · nombre repetido: el 409 queda en el campo y lo escrito no se pierde', async () => {
    const { raiz } = await montar(BandejaDelSocioComponent)
    await pulsar(raiz, 'Nueva carpeta')
    const campo = await escribir(raiz, 'Nombre de la carpeta', 'pedidos')
    await pulsar(dialogoAbierto(raiz)!, 'Crear la carpeta')
    expect(dialogoAbierto(raiz)).not.toBeNull()
    expect(campo.getAttribute('aria-invalid')).toBe('true')
    expect(texto(raiz.querySelector('[role="alert"]')!)).toBe('Ya hay una carpeta con ese nombre. Elegí otro nombre.')
    expect(campo.value).toBe('pedidos')
  })

  it('correcto · crear una carpeta cierra el diálogo y avisa', async () => {
    const { raiz, doble } = await montar(BandejaDelSocioComponent)
    await pulsar(raiz, 'Nueva carpeta')
    await escribir(raiz, 'Nombre de la carpeta', '  Envíos  ')
    await pulsar(dialogoAbierto(raiz)!, 'Crear la carpeta')
    expect(dialogoAbierto(raiz)).toBeNull()
    expect(doble.backend.carpetas.map((c) => c.nombre)).toContain('Envíos')
    expect(texto(raiz)).toContain('Carpeta «Envíos» creada.')
  })

  it('renombrar parte del nombre actual y guarda el nuevo', async () => {
    const { raiz, doble } = await montar(BandejaDelSocioComponent)
    await pulsar(raiz, 'Renombrar la carpeta Reclamos')
    const campo = await escribir(raiz, 'Nombre de la carpeta', 'Reclamos 2026')
    expect(campo.value).toBe('Reclamos 2026')
    await pulsar(dialogoAbierto(raiz)!, 'Guardar el nombre')
    expect(doble.backend.carpetas.find((c) => c.nombre === 'Reclamos 2026')).toBeDefined()
  })

  it('borrar pide confirmación; al confirmar, sus conversaciones quedan sin carpeta', async () => {
    const { raiz, doble } = await montar(BandejaDelSocioComponent)
    await pulsar(raiz, 'Borrar la carpeta Pedidos')
    expect(texto(dialogoAbierto(raiz)!)).toContain('pasan a «Sin carpeta»')
    await pulsar(dialogoAbierto(raiz)!, 'Borrar la carpeta')
    expect(doble.backend.carpetas.some((c) => c.nombre === 'Pedidos')).toBe(false)
    expect(doble.backend.conversaciones[0]?.carpetaId).toBeUndefined()
  })

  it('«Mover a…» con teclado: elegir destino en el select y confirmar mueve la conversación', async () => {
    const { raiz, doble } = await montar(BandejaDelSocioComponent)
    await pulsar(raiz, 'Mover la conversación con Carla P.')
    const dialogo = dialogoAbierto(raiz)!
    expect(boton(dialogo, 'Mover').disabled).toBe(true)
    await elegirOpcion(dialogo, 'Carpeta destino', 'Mayoristas')
    await pulsar(dialogo, 'Mover')
    expect(doble.backend.conversaciones[2]?.carpetaId).toBe(doble.backend.carpetas[2]?.carpetaId)
    expect(texto(raiz)).toContain('movida a «Mayoristas»')
  })

  it('abrir una conversación la marca como actual (aria-current), no solo con color', async () => {
    const { raiz } = await montar(BandejaDelSocioComponent)
    await pulsar(raiz, 'Luis M.')
    expect(boton(raiz, 'Luis M.').getAttribute('aria-current')).toBe('true')
    await estable()
    expect(texto(raiz.querySelector('.conversacion')!)).toContain('Luis M.')
  })
})
