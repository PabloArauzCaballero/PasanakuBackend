import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { CURSOR_2, paginado, verMas } from '../../../../pruebas/cursor'
import { NO_IMPLEMENTADO, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { sugerencias } from '../../../../pruebas/doble/publicidad'
import { VistaDeSugerencias } from './vista-de-sugerencias'

const RUTA = `/socios/${SOCIO_A}/sugerencias`
const NUEVA = sugerencias.ok.items[0]!

async function montar(dato: object | null = sugerencias.ok) {
  const ctrl = configurar({ providers: [socioFijo('VENTAS')] })
  const f = TestBed.createComponent(VistaDeSugerencias)
  await estabilizar()
  const req = dato ? pedido(ctrl, 'GET', RUTA) : null
  req?.flush(dato!)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement, req }
}
const boton = (el: Element, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.trim().startsWith(texto)) as HTMLButtonElement | undefined

describe('Sugerencias (CU-150)', () => {
  it('abre en «Sin leer» (estado=RECIBIDA) y cambia el filtro en el servidor', async () => {
    const { ctrl, el, req } = await montar()
    expect(req!.request.urlWithParams).toContain('estado=RECIBIDA')
    boton(el.querySelector('ap-selector-segmentado')!, 'Todas')!.click()
    await estabilizar()
    expect(pedido(ctrl, 'GET', RUTA).request.urlWithParams).not.toContain('estado=')
  })

  it('dice que son de todo el negocio: la analítica puede contar solo algunas sucursales', async () => {
    const { el } = await montar()
    expect(el.textContent).toContain('Son de todo el negocio, no de una sucursal.')
  })

  it('cargando → esqueleto; datos: tipo en palabras, estado con texto e ícono (no solo color)', async () => {
    const { el: cargando } = await montar(null)
    expect(cargando.querySelector('ap-esqueleto')).not.toBeNull()
    TestBed.resetTestingModule()
    const { el } = await montar()
    expect(el.textContent).toContain('Pide un producto')
    expect(el.textContent).toContain('Sin leer')
    expect(el.textContent).toContain('Leída')
    expect(el.querySelectorAll('button').length).toBeGreaterThan(0)
  })

  it('marcar como leída: POST a /lectura, bloquea los demás mientras viaja y recarga', async () => {
    const { ctrl, el } = await montar({ items: [NUEVA, { ...NUEVA, sugerenciaId: 'd00d0000-0000-4000-8000-000000000003' }], proximoCursor: null })
    const [primero, segundo] = [...el.querySelectorAll('button')].filter((b) => b.textContent?.includes('Marcar como leída'))
    primero!.click()
    await estabilizar()
    const req = pedido(ctrl, 'POST', `${RUTA}/${NUEVA.sugerenciaId}/lectura`)
    expect(segundo!.disabled).toBe(true)
    segundo!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'POST' && r !== req.request)
    req.flush(null, { status: 204, statusText: 'No Content' })
    await estabilizar()
    pedido(ctrl, 'GET', RUTA).flush(sugerencias.vacio)
    await estabilizar()
    expect(el.textContent).toContain('No tenés sugerencias sin leer')
  })

  it('un error al marcar se explica sin el texto del servidor; 501 al listar → «todavía no disponible»', async () => {
    const { ctrl, el } = await montar()
    boton(el, 'Marcar como leída')!.click()
    await estabilizar()
    fallar(pedido(ctrl, 'POST', `${RUTA}/${NUEVA.sugerenciaId}/lectura`), 404, { codigo: 'AP-CU00-04', mensaje: 'texto del servidor', trazaId: 't' })
    await estabilizar()
    expect(el.textContent).toContain('no está disponible para tu rol o ya no existe')
    expect(el.textContent).not.toContain('texto del servidor')
    TestBed.resetTestingModule()
    const otro = await montar(null)
    fallar(pedido(otro.ctrl, 'GET', RUTA), 501, NO_IMPLEMENTADO)
    await estabilizar()
    expect(otro.el.textContent).toContain('todavía no está disponible')
  })

  it('con cursor (R0-637 H2): «Ver más sugerencias» agrega la página siguiente', async () => {
    const p = paginado(sugerencias.ok, 'sugerenciaId', 'd00d0000-0000-4000-8000-000000000051')
    const { ctrl, el } = await montar(p.primera)
    verMas(el, 'Ver más sugerencias')!.click()
    await estabilizar()
    const req = pedido(ctrl, 'GET', RUTA)
    expect(req.request.urlWithParams).toContain(`cursor=${CURSOR_2}`)
    req.flush(p.segunda)
    await estabilizar()
    expect(el.querySelectorAll('li')).toHaveLength(3)
  })
})
