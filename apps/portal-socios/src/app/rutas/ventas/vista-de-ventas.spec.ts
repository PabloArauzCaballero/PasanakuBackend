import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { CURSOR_2, paginado, verMas } from '../../../../pruebas/cursor'
import { error, NO_IMPLEMENTADO, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { ventas } from '../../../../pruebas/doble/publicidad'
import { VistaDeVentas } from './vista-de-ventas'

const RUTA = `/socios/${SOCIO_A}/ventas`

async function montar() {
  const ctrl = configurar({ providers: [socioFijo('VENTAS')] })
  const f = TestBed.createComponent(VistaDeVentas)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement }
}

describe('Ventas (CU-148)', () => {
  it('cargando → esqueleto con nombre', async () => {
    const { el } = await montar()
    expect(el.querySelector('ap-esqueleto')).not.toBeNull()
  })

  it('datos: importes con el componente de dinero y estado con texto e ícono (no solo color)', async () => {
    const { ctrl, el } = await montar()
    const req = pedido(ctrl, 'GET', RUTA)
    expect(req.request.url).toContain('limite=50')
    req.flush(ventas.ok)
    await estabilizar()
    expect(el.querySelectorAll('tbody tr')).toHaveLength(4)
    expect(el.querySelectorAll('ap-monto')).toHaveLength(4)
    const chips = [...el.querySelectorAll('ap-chip-estado')]
    expect(chips.map((c) => c.textContent?.trim())).toEqual(['Pago retenido', 'Liberada', 'Cancelada', 'Pago revertido'])
    expect(el.querySelectorAll('tbody tr')[3]!.textContent).toContain('Se descontó de tu billetera')
    expect(chips.every((c) => c.querySelector('ap-icono'))).toBe(true)
  })

  it('filtrar por estado pide al servidor con ese estado; vacío por filtro orienta', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', RUTA).flush(ventas.ok)
    await estabilizar()
    ;[...el.querySelectorAll<HTMLElement>('ap-selector-segmentado button, ap-selector-segmentado [role="radio"]')].find((b) => b.textContent?.includes('Canceladas'))!.click()
    await estabilizar()
    const req = pedido(ctrl, 'GET', RUTA)
    expect(req.request.url).toContain('estado=CANCELADA')
    req.flush(ventas.vacio)
    await estabilizar()
    expect(el.textContent).toContain('No hay ventas en este estado')
  })

  it('vacío sin filtro: dice por qué y qué hacer', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', RUTA).flush(ventas.vacio)
    await estabilizar()
    expect(el.textContent).toContain('Todavía no tenés ventas')
  })

  it('con más páginas lo dice y ofrece seguir (R0-637 H2: ya no alcanza con avisar)', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', RUTA).flush({ ...ventas.ok, proximoCursor: 'c2' })
    await estabilizar()
    expect(verMas(el, 'Ver más ventas')).toBeDefined()
  })

  it('403 AP-CU148-01 se explica; 501 «todavía no disponible»', async () => {
    const { ctrl, el } = await montar()
    fallar(pedido(ctrl, 'GET', RUTA), 403, error('AP-CU148-01'))
    await estabilizar()
    expect(el.textContent).toContain('Tu rol no puede ver las ventas')
    // R0-637 H8: repetir un 403 da lo mismo; se ofrece otra salida, no «Volver a intentar».
    expect([...el.querySelectorAll('button')].some((b) => b.textContent?.includes('Volver a intentar'))).toBe(false)
    expect(el.querySelector('a[href="/analitica"]')).not.toBeNull()
    ;[...el.querySelector('ap-selector-segmentado')!.querySelectorAll('button')].find((b) => b.textContent?.includes('Retenidas'))!.click()
    await estabilizar()
    fallar(pedido(ctrl, 'GET', RUTA), 501, NO_IMPLEMENTADO)
    await estabilizar()
    expect(el.textContent).toContain('todavía no está disponible')
  })

  it('con cursor (R0-637 H2): «Ver más ventas» pide la página siguiente y la agrega', async () => {
    const { ctrl, el } = await montar()
    const p = paginado(ventas.ok, 'compraId', 'b1a2c3d4-0000-4000-8000-000000000051')
    pedido(ctrl, 'GET', RUTA).flush(p.primera)
    await estabilizar()
    verMas(el, 'Ver más ventas')!.click()
    await estabilizar()
    const req = pedido(ctrl, 'GET', RUTA)
    expect(req.request.urlWithParams).toContain(`cursor=${CURSOR_2}`)
    req.flush(p.segunda)
    await estabilizar()
    expect(el.querySelectorAll('tbody tr')).toHaveLength(5)
    expect(verMas(el, 'Ver más ventas')).toBeUndefined()
  })

  it('quien ve las ventas sin poder entregarlas no recibe el botón (el servidor lo rechaza igual)', async () => {
    const ctrl = configurar({ providers: [socioFijo('ATENCION', true, { permisos: ['VENTAS_VER'] })] })
    const el = TestBed.createComponent(VistaDeVentas).nativeElement as HTMLElement
    await estabilizar()
    pedido(ctrl, 'GET', RUTA).flush(ventas.ok)
    await estabilizar()
    expect(el.querySelectorAll('tbody tr')).toHaveLength(4)
    expect(el.textContent).not.toContain('Confirmar entrega de')
  })
})
