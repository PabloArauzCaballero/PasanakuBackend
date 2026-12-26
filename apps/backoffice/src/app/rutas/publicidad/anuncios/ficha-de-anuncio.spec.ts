import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { boton, configurar, esperar, GW, montar, texto } from '../publicidad.apoyo'
import { anuncio, CON_VISTAS, enLaRuta, ID } from './anuncios.apoyo'
import { FichaDeAnuncio } from './ficha-de-anuncio'

const BASE = `${GW}/anuncios`
const IMAGEN = `${BASE}/imagenes/p-1/contenido`
const ARMAR = 'PUBLICIDAD_ANUNCIANTES'
const APROBAR = 'PUBLICIDAD_APROBAR_CAMPANA'

beforeEach(() => {
  olvidarIntentos()
  Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:imagen'), revokeObjectURL: vi.fn() })
})

async function ficha(permisos: string[], a = anuncio()) {
  const http = configurar(permisos, [enLaRuta(ID)])
  const f = await montar(FichaDeAnuncio)
  http.expectOne(`${BASE}/campanas/${ID}`).flush(a)
  await esperar(f)
  http.expectOne(IMAGEN).flush(new Blob(['x']))
  await esperar(f)
  return { f, http }
}

describe('anuncios · ficha', () => {
  it('con vistas da cada número con su definición; sin vistas lo dice', async () => {
    const { f } = await ficha([ARMAR], anuncio({ desempeno: CON_VISTAS }))
    expect(texto(f)).toContain('4,00 %')
    expect(texto(f)).toContain('Hasta 3 veces por día')
    expect(texto(f)).toContain('Publicidad · Socio SRL')
    expect(texto(f)).toContain('9 ene 2027, 23:59')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('por toque dice que lo que pasa de lo del día no se cobra', async () => {
    expect(texto((await ficha([ARMAR], anuncio({ cobro: 'POR_TOQUE' }))).f)).toContain('ese toque no se cobra')
  })

  it('la imagen se pide una sola vez, y si falla se puede reintentar', async () => {
    const { f, http } = await ficha([ARMAR])
    await esperar(f)
    http.expectNone(IMAGEN)
    expect(f.nativeElement.querySelector('img')?.getAttribute('alt')).toBe('Llevate dos')
    boton(f.nativeElement, 'Actualizar')!.click()
    http.expectOne(`${BASE}/campanas/${ID}`).flush(anuncio({ piezaCreativaId: 'p-9' }))
    await esperar(f)
    http.expectOne(`${BASE}/imagenes/p-9/contenido`).error(new ProgressEvent('x'))
    await esperar(f)
    boton(f.nativeElement, 'Volver a intentar')!.click()
    http.expectOne(`${BASE}/imagenes/p-9/contenido`)
  })

  it('quien arma pausa y no aprueba', async () => {
    const { f, http } = await ficha([ARMAR])
    expect(texto(f)).toContain('Todavía no lo vio nadie')
    boton(f.nativeElement, 'Poner en pausa')!.click()
    await esperar(f)
    ;[...document.querySelectorAll('button')].filter((b) => b.textContent?.trim() === 'Poner en pausa').at(-1)!.click()
    http.expectOne(`${BASE}/campanas/${ID}/pausa`).flush(anuncio({ estado: 'PAUSADA' }))
    await esperar(f)
    http.expectOne(`${BASE}/campanas/${ID}`).flush(anuncio({ estado: 'PAUSADA' }))
    await esperar(f)
    expect(texto(f)).toContain('Quedó en pausa.')
    expect(boton(f.nativeElement, 'Volver a mostrarlo')).toBeDefined()
  })

  it('en revisión, solo decide quien aprueba, y decir que no exige motivo', async () => {
    const quienArma = await ficha([ARMAR], anuncio({ estado: 'EN_REVISION' }))
    expect(boton(quienArma.f.nativeElement.querySelector('.pantalla'), 'Aprobar')).toBeUndefined()
    TestBed.resetTestingModule()
    const { f, http } = await ficha([APROBAR], anuncio({ estado: 'EN_REVISION' }))
    boton(f.nativeElement, 'No aprobar')!.click()
    await esperar(f)
    const confirmar = () => [...document.querySelectorAll('button')].filter((b) => b.textContent?.trim() === 'No aprobar').at(-1)!.click()
    confirmar()
    await esperar(f)
    http.expectNone((r) => r.method === 'POST')
    expect(document.body.textContent).toContain('Contá por qué')
  })

  it('sin autor registrado no ofrece aprobar ni volver a mostrarlo: explica por qué y ofrece duplicar', async () => {
    const quienAprueba = await ficha([APROBAR], anuncio({ estado: 'EN_REVISION', sinAutor: true }))
    expect(boton(quienAprueba.f.nativeElement.querySelector('.pantalla'), 'Aprobar')).toBeUndefined()
    expect(boton(quienAprueba.f.nativeElement, 'No aprobar')).toBeDefined()
    expect(texto(quienAprueba.f)).toContain('No quedó registrado quién lo creó')
    TestBed.resetTestingModule()
    const { f } = await ficha([ARMAR], anuncio({ estado: 'PAUSADA', sinAutor: true }))
    expect(boton(f.nativeElement.querySelector('.pantalla'), 'Volver a mostrarlo')).toBeUndefined()
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
    boton(f.nativeElement, 'Duplicar')!.click()
    expect(ir).toHaveBeenCalledWith(['/publicidad/anuncios/nuevo'], { queryParams: { copiar: ID } })
  })

  it('en pausa dice quién lo pausó, y la plataforma puede hacer suya la pausa de quien anuncia', async () => {
    const deLaPlataforma = await ficha([ARMAR], anuncio({ estado: 'PAUSADA', pausadoPorLaPlataforma: true }))
    expect(texto(deLaPlataforma.f)).toContain('Lo puso en pausa la plataforma')
    expect(boton(deLaPlataforma.f.nativeElement.querySelector('.pantalla'), 'Poner en pausa')).toBeUndefined()
    expect(boton(deLaPlataforma.f.nativeElement.querySelector('.pantalla'), 'Volver a mostrarlo')).toBeDefined()
    TestBed.resetTestingModule()
    const { f } = await ficha([ARMAR], anuncio({ estado: 'PAUSADA', pausadoPorLaPlataforma: false }))
    expect(texto(f)).toContain('Lo puso en pausa quien anuncia')
    expect(boton(f.nativeElement.querySelector('.pantalla'), 'Poner en pausa')).toBeDefined()
  })
})
