import type { HttpTestingController } from '@angular/common/http/testing'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { boton, esperar, texto } from '../../publicidad/publicidad.apoyo'
import { A, configurar, respuesta } from '../soporte.apoyo'
import { PantallaDeRespuestas } from './pantalla-de-respuestas'

/** CU-161 · Respuestas guardadas. El backend es un doble con la forma del contrato (regla 65). */
const LISTA = `${A}/respuestas`
type F = ComponentFixture<PantallaDeRespuestas>

const JEFATURA = ['TICKET_ATENDER', 'RESPUESTA_SOPORTE_EDITAR']
async function abrir(elementos: unknown[] | null = [respuesta()], permisos = JEFATURA): Promise<{ http: HttpTestingController; f: F }> {
  const http = configurar(permisos)
  const f = TestBed.createComponent(PantallaDeRespuestas)
  await esperar(f)
  if (elementos) await lista(http, f, elementos)
  return { http, f }
}
async function lista(http: HttpTestingController, f: F, elementos: unknown[]) {
  await esperar(f)
  http.expectOne((r) => r.method === 'GET' && r.url === LISTA).flush({ elementos })
  await esperar(f)
}
async function escribir(f: F, selector: string, valor: string) {
  const c = document.querySelector<HTMLInputElement>(selector)!
  c.value = valor
  c.dispatchEvent(new Event('input'))
  await esperar(f)
}
const dialogo = () => document.querySelector('ap-dialogo-de-respuesta')!

describe('Respuestas guardadas (CU-161)', () => {
  it('correcto · crear manda versión 0 con un id propio, y reintentar tras un corte usa el mismo', async () => {
    const { http, f } = await abrir([])
    expect(texto(f)).toContain('Todavía no hay respuestas guardadas.')
    boton(document.querySelector('ap-cabecera-de-pagina')!, 'Nueva respuesta')!.click()
    await esperar(f)
    boton(dialogo(), 'Guardar')!.click()
    await esperar(f)
    expect(dialogo().textContent).toContain('Escribí un título de 3 a 80 letras.')
    expect(dialogo().textContent).toContain('Escribí el texto.')
    await escribir(f, 'ap-dialogo-de-respuesta ap-campo input', ' Pago demorado ')
    await escribir(f, 'ap-dialogo-de-respuesta textarea', 'Tarda hasta un día hábil.')
    boton(dialogo(), 'Guardar')!.click()
    await esperar(f)
    const primero = http.expectOne((r) => r.method === 'PUT')
    expect(primero.request.body).toEqual({ titulo: 'Pago demorado', texto: 'Tarda hasta un día hábil.', categoria: undefined, version: 0 })
    primero.flush({}, { status: 500, statusText: 'x' })
    await esperar(f)
    expect(document.querySelector<HTMLTextAreaElement>('ap-dialogo-de-respuesta textarea')!.value).toBe('Tarda hasta un día hábil.')
    boton(dialogo(), 'Guardar')!.click()
    await esperar(f)
    const segundo = http.expectOne((r) => r.method === 'PUT')
    expect(segundo.request.url).toBe(primero.request.url)
    segundo.flush(respuesta())
    await lista(http, f, [respuesta()])
    expect(texto(f)).toContain('1 respuesta')
    expect(texto(f)).toContain('la cambió Beto')
  })

  it('límite · buscar ignora acentos y mayúsculas; sin coincidencias lo dice', async () => {
    const { f } = await abrir([respuesta(), respuesta({ respuestaId: 'r-2', titulo: 'Cambio de número', texto: 'Se hace en Perfil.' })])
    await escribir(f, 'ap-campo-busqueda input', 'NUMERO')
    expect([...document.querySelectorAll('.encabezado > h2')].map((h) => h.textContent)).toEqual(['Cambio de número'])
    await escribir(f, 'ap-campo-busqueda input', 'zzz')
    expect(texto(f)).toContain('Ninguna respuesta coincide')
  })

  it('inválido · otra persona la cambió: el diálogo queda abierto con lo escrito y lo explica', async () => {
    const { http, f } = await abrir()
    boton(document.querySelector('li')!, 'Editar')!.click()
    await esperar(f)
    await escribir(f, 'ap-dialogo-de-respuesta textarea', 'Mi versión')
    boton(dialogo(), 'Guardar')!.click()
    await esperar(f)
    const p = http.expectOne((r) => r.method === 'PUT')
    expect((p.request.body as { version: number }).version).toBe(3)
    p.flush({ codigo: 'AP-CU161-06', mensaje: 'crudo', trazaId: 't' }, { status: 409, statusText: 'x' })
    await esperar(f)
    expect(dialogo().textContent).toContain('Otra persona cambió o archivó esta respuesta')
    expect(document.querySelector<HTMLTextAreaElement>('ap-dialogo-de-respuesta textarea')!.value).toBe('Mi versión')
  })

  it('inválido · si no carga, ofrece reintentar', async () => {
    const { http, f } = await abrir(null)
    http.expectOne(LISTA).flush({ mensaje: 'crudo' }, { status: 503, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('No pudimos traer las respuestas guardadas.')
    expect(texto(f)).not.toContain('crudo')
    boton(document.querySelector('ap-estado-de-error')!, 'Volver a intentar')!.click()
    await lista(http, f, [respuesta()])
    expect(texto(f)).toContain('Pago demorado')
  })

  it('quien atiende las ve y las busca, pero no puede crear, cambiar ni archivar', async () => {
    const { f } = await abrir([respuesta()], ['TICKET_ATENDER'])
    expect(texto(f)).toContain('Tu pago tarda hasta un día hábil.')
    for (const b of ['Nueva respuesta', 'Editar', 'Archivar', 'Ver cambios']) expect(texto(f)).not.toContain(b)
  })

  it('quien atiende y no hay ninguna: dice quién las crea, sin ofrecerle crearla', async () => {
    const { f } = await abrir([], ['TICKET_ATENDER'])
    expect(texto(f)).toContain('La jefatura de soporte las crea.')
    expect(texto(f)).not.toContain('Nueva respuesta')
  })

  it('la jefatura ve quién cambió qué, y pide lo anterior desde la última versión vista', async () => {
    const { http, f } = await abrir()
    boton(document.querySelector('li')!, 'Ver cambios')!.click()
    await esperar(f)
    const v = (version: number, p = {}) => ({ version, titulo: 'Pago demorado', texto: `Texto ${version}`, activa: true, autor: { operadorId: 'x', alias: 'Beto', soyYo: false }, ocurridoEn: '2026-12-20T13:00:00Z', ...p })
    const pedido = () => http.expectOne((r) => r.url.endsWith('/versiones'))
    const primero = pedido()
    expect(primero.request.params.has('antesDeVersion')).toBe(false)
    primero.flush({ elementos: [v(3, { activa: false }), v(2)], hayMas: true })
    await esperar(f)
    const cajon = document.querySelector('ap-cambios-de-respuesta')!
    expect(cajon.textContent).toContain('La archivó Beto')
    expect(cajon.textContent).toContain('Texto 2')
    boton(cajon, 'Ver cambios anteriores')!.click()
    await esperar(f)
    const segundo = pedido()
    expect(segundo.request.params.get('antesDeVersion')).toBe('2')
    segundo.flush({ elementos: [v(1)], hayMas: false })
    await esperar(f)
    expect(cajon.textContent).toContain('La creó Beto')
    expect(boton(cajon, 'Ver cambios anteriores')).toBeFalsy()
  })
})
