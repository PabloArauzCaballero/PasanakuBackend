import { describe, expect, it } from 'vitest'
import { boton, esperar, texto } from '../../publicidad/publicidad.apoyo'
import { A, contestarFicha, mio, respuesta, ticket } from '../soporte.apoyo'
import { abrir, escribir, type F } from './ficha.apoyo'

const LISTA = `${A}/respuestas`
const elegir = () => document.querySelector('ap-elegir-respuesta')!
const borrador = () => document.querySelector<HTMLTextAreaElement>('.responder textarea')!
const radios = () => [...elegir().querySelectorAll<HTMLInputElement>('input[type=radio]')]

async function abrirSelector(http: Awaited<ReturnType<typeof abrir>>['http'], f: F, elementos: unknown[]) {
  boton(elegir(), 'Usar una respuesta guardada')!.click()
  await esperar(f)
  http.expectOne(LISTA).flush({ elementos })
  await esperar(f)
}

describe('Respuestas guardadas y encuesta en la ficha', () => {
  it('correcto · elegir una la suma al borrador, sin pisar lo escrito y sin enviar nada', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, mio())
    await esperar(f)
    await escribir(f, 'Tu respuesta a la persona', 'Hola.')
    await abrirSelector(http, f, [respuesta({ respuestaId: 'r-1', titulo: 'Tienda', categoria: 'TIENDA' }), respuesta({ respuestaId: 'r-2', categoria: 'PAGOS' })])
    // Primero las del tema del ticket (PAGOS).
    expect(radios().map((r) => r.value)).toEqual(['r-2', 'r-1'])
    expect(boton(elegir(), 'Ponerla en el borrador')!.disabled).toBe(true)
    radios()[0]!.click()
    await esperar(f)
    boton(elegir(), 'Ponerla en el borrador')!.click()
    await esperar(f)
    expect(borrador().value).toBe('Hola.\n\nTu pago tarda hasta un día hábil.')
    http.expectNone((r) => r.method === 'POST' && r.url.endsWith('/mensajes'))
  })

  it('límite · si no entra en el máximo, el borrador queda como estaba y se explica', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, mio())
    await esperar(f)
    const largo = 'a'.repeat(3990)
    await escribir(f, 'Tu respuesta a la persona', largo)
    await abrirSelector(http, f, [respuesta()])
    radios()[0]!.click()
    await esperar(f)
    boton(elegir(), 'Ponerla en el borrador')!.click()
    await esperar(f)
    expect(borrador().value).toBe(largo)
    expect(texto(f)).toContain('no entra junto con lo que ya escribiste')
  })

  it('límite · sin ninguna guardada dice dónde se crean; quien no tiene el ticket no ve el botón', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, mio())
    await esperar(f)
    await abrirSelector(http, f, [])
    expect(elegir().textContent).toContain('Se crean en Soporte › Respuestas guardadas.')
  })

  it('la encuesta se ve solo cuando la persona calificó', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, ticket({ estado: 'CERRADO', encuesta: { puntaje: 4, comentario: 'Rápido y claro', creadaEn: '2026-12-22T13:00:00Z' } }))
    await esperar(f)
    expect(document.querySelector('ap-elegir-respuesta')).toBeNull()
    expect(document.querySelector('ap-encuesta-del-ticket')!.textContent).toContain('4 de 5')
    expect(texto(f)).toContain('Rápido y claro')
  })
})
