import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { CURSOR_2, paginado, verMas } from '../../../../pruebas/cursor'
import { error, NO_IMPLEMENTADO, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { resenas } from '../../../../pruebas/doble/publicidad'
import type { Rol } from '../../nucleo/roles'
import { VistaDeResenas } from './vista-de-resenas'

const RUTA = `/socios/${SOCIO_A}/resenas`
const B = resenas.ok.items[1]!

async function montar(dato: object | null = resenas.ok, rol: Rol = 'ATENCION') {
  const ctrl = configurar({ providers: [socioFijo(rol)] })
  const f = TestBed.createComponent(VistaDeResenas)
  await estabilizar()
  if (dato) pedido(ctrl, 'GET', RUTA).flush(dato)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement }
}
const boton = (el: Element, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.trim().startsWith(texto)) as HTMLButtonElement | undefined
const tarjeta = (el: HTMLElement, autor: string) => [...el.querySelectorAll('ap-tarjeta-de-resena')].find((t) => t.querySelector('h3')?.textContent?.includes(autor))! as HTMLElement
async function responder(el: HTMLElement, autor: string, texto: string) {
  boton(tarjeta(el, autor), 'Responder')?.click()
  await estabilizar()
  const area = tarjeta(el, autor).querySelector('textarea')!
  area.value = texto
  area.dispatchEvent(new Event('input'))
  await estabilizar()
  boton(tarjeta(el, autor), 'Publicar respuesta')!.click()
  await estabilizar()
}

describe('Reseñas (CU-150)', () => {
  it('dice que son de todo el negocio: la analítica puede contar solo algunas sucursales', async () => {
    const { el } = await montar()
    expect(el.textContent).toContain('Son de todo el negocio, no de una sucursal.')
  })

  it('cargando → esqueleto', async () => {
    const { el } = await montar(null)
    expect(el.querySelector('ap-esqueleto')).not.toBeNull()
  })

  it('datos: resumen con coma decimal, estrellas con nombre accesible, respuesta publicada y reseña sin texto explicada', async () => {
    const { el } = await montar()
    expect(el.textContent).toContain('4,3 de 5 en 64 reseñas')
    expect(tarjeta(el, 'Cliente A.').querySelector('ap-estrellas')!.getAttribute('aria-label')).toBeTruthy()
    expect(tarjeta(el, 'Cliente C.').textContent).toContain('Gracias por tu compra.')
    expect(tarjeta(el, 'Cliente C.').textContent).toContain('Calificó sin dejar comentario.')
    expect(boton(tarjeta(el, 'Cliente C.'), 'Responder')).toBeUndefined()
  })

  it('«Sin responder» pide sinResponder=true al servidor', async () => {
    const { ctrl, el } = await montar()
    boton(el.querySelector('ap-selector-segmentado')!, 'Sin responder')!.click()
    await estabilizar()
    const req = pedido(ctrl, 'GET', RUTA)
    expect(req.request.urlWithParams).toContain('sinResponder=true')
    req.flush(resenas.vacio)
    await estabilizar()
    expect(el.textContent).toContain('No te queda ninguna reseña por responder')
  })

  it('responder: vacío se marca en el campo; luego POST con Idempotency-Key, bloqueado mientras viaja', async () => {
    const { ctrl, el } = await montar()
    await responder(el, 'Cliente B.', '   ')
    ctrl.expectNone((r) => r.method === 'POST')
    expect(tarjeta(el, 'Cliente B.').textContent).toContain('Escribí tu respuesta')
    await responder(el, 'Cliente B.', 'Lamentamos lo de la caja; te mandamos otra.')
    const req = pedido(ctrl, 'POST', `${RUTA}/${B.resenaId}/respuesta`)
    expect(req.request.body).toEqual({ texto: 'Lamentamos lo de la caja; te mandamos otra.' })
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
    expect(boton(tarjeta(el, 'Cliente B.'), 'Publicando')!.disabled).toBe(true)
    boton(tarjeta(el, 'Cliente B.'), 'Publicando')!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'POST' && r !== req.request)
    req.flush({ ...B, respuestaSocio: 'Lamentamos lo de la caja; te mandamos otra.', respondidaEn: '2026-12-05T12:00:00Z' })
    await estabilizar()
    expect(el.textContent).toContain('Publicamos tu respuesta a Cliente B.')
    pedido(ctrl, 'GET', RUTA).flush(resenas.ok)
  })

  it('AP-CU141-03 vuelve al campo de la respuesta y lo escrito se conserva', async () => {
    const { ctrl, el } = await montar()
    await responder(el, 'Cliente B.', 'llamame al 70000000')
    fallar(pedido(ctrl, 'POST', `${RUTA}/${B.resenaId}/respuesta`), 422, error('AP-CU141-03'))
    await estabilizar()
    const t = tarjeta(el, 'Cliente B.')
    expect(t.querySelector('ap-area-de-texto')!.textContent).toContain('no se puede publicar así')
    expect(t.querySelector('textarea')!.value).toBe('llamame al 70000000')
    expect(t.querySelector('textarea')!.getAttribute('aria-invalid')).toBe('true')
  })

  it('VENTAS lee pero no responde: no hay botón y se le explica', async () => {
    const { el } = await montar(resenas.ok, 'VENTAS')
    expect(boton(el, 'Responder')).toBeUndefined()
    expect(el.textContent).toContain('Las responden Administración y Atención')
  })

  it('vacío orienta; 501 → «todavía no disponible»', async () => {
    const { el } = await montar(resenas.vacio)
    expect(el.textContent).toContain('Aparecen cuando un cliente confirma la entrega')
    TestBed.resetTestingModule()
    const otro = await montar(null)
    fallar(pedido(otro.ctrl, 'GET', RUTA), 501, NO_IMPLEMENTADO)
    await estabilizar()
    expect(otro.el.textContent).toContain('todavía no está disponible')
  })

  it('con cursor (R0-637 H2): «Ver más reseñas» agrega la página siguiente', async () => {
    const p = paginado(resenas.ok, 'resenaId', 'c0ffee00-0000-4000-8000-000000000051')
    const { ctrl, el } = await montar(p.primera)
    verMas(el, 'Ver más reseñas')!.click()
    await estabilizar()
    const req = pedido(ctrl, 'GET', RUTA)
    expect(req.request.urlWithParams).toContain(`cursor=${CURSOR_2}`)
    req.flush(p.segunda)
    await estabilizar()
    expect(el.querySelectorAll('ap-tarjeta-de-resena')).toHaveLength(4)
  })
})
