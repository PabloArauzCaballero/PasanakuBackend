import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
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
    expect(el.querySelectorAll('tbody tr')).toHaveLength(3)
    expect(el.querySelectorAll('ap-monto')).toHaveLength(3)
    const chips = [...el.querySelectorAll('ap-chip-estado')]
    expect(chips.map((c) => c.textContent?.trim())).toEqual(['Pago retenido', 'Liberada', 'Cancelada'])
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

  it('con más páginas lo dice', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', RUTA).flush({ ...ventas.ok, proximoCursor: 'c2' })
    await estabilizar()
    expect(el.textContent).toContain('Mostramos las 50 ventas más recientes')
  })

  it('403 AP-CU148-01 se explica; 501 «todavía no disponible»', async () => {
    const { ctrl, el } = await montar()
    fallar(pedido(ctrl, 'GET', RUTA), 403, error('AP-CU148-01'))
    await estabilizar()
    expect(el.textContent).toContain('Tu rol no puede ver las ventas')
    ;[...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Volver a intentar'))!.click()
    await estabilizar()
    fallar(pedido(ctrl, 'GET', RUTA), 501, NO_IMPLEMENTADO)
    await estabilizar()
    expect(el.textContent).toContain('todavía no está disponible')
  })
})
