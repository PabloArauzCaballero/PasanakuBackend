import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import { describe, expect, it, vi } from 'vitest'
import { estabilizar, fallar, pedido } from '../../../../pruebas/entorno'
import { error } from '../../../../pruebas/doble/comunes'
import { desafio, evidencia, retiro } from '../../../../pruebas/doble/nucleo'
import { DESAFIOS, RETIROS, VERIFICACION, boton, escribirCodigo, hastaElCodigo, montar } from '../../../../pruebas/retiro'

type Montado = Awaited<ReturnType<typeof montar>>

/** Con el código puesto, deja viajando el primer pedido de retiro. */
async function primerPedido({ ctrl, el }: Montado) {
  await hastaElCodigo(el, ctrl)
  await escribirCodigo(el, '123456')
  boton(el, 'Confirmar retiro')?.click()
  await estabilizar()
  pedido(ctrl, 'POST', VERIFICACION).flush(evidencia)
  await estabilizar()
  return pedido(ctrl, 'POST', RETIROS)
}
const claveDe = (r: { request: { headers: { get(n: string): string | null } } }) => r.request.headers.get('Idempotency-Key')

describe('Ya hay un retiro igual (422 AP-CU11-25)', () => {
  const avisado = async () => {
    const m = await montar()
    const primero = await primerPedido(m)
    expect(primero.request.body.esOtro).toBeUndefined()
    fallar(primero, 422, error('AP-CU11-25', { ordenRetiroId: 'x', estado: 'EN_PROCESO', pedidoEn: '2026-12-25T15:00:00Z' }))
    await estabilizar()
    expect(m.el.textContent).toContain('¿Es otro retiro?')
    expect(m.el.textContent).toContain('Procesando')
    m.ctrl.expectNone((r) => r.url.endsWith('/retiros'))
    return { ...m, clave: claveDe(primero) }
  }

  it('lo pregunta y no pide otro solo; si la persona dice que es otro, repite con la misma clave, el mismo código y «esOtro»', async () => {
    const m = await avisado()
    boton(m.el, 'Es otro')!.click()
    await estabilizar()
    const otro = pedido(m.ctrl, 'POST', RETIROS)
    expect(claveDe(otro)).toBe(m.clave)
    expect(otro.request.body).toEqual({ monto: { monto: '500.00', moneda: 'BOB' }, evidenciaMfa: evidencia.evidencia, esOtro: true })
    otro.flush(retiro)
    await estabilizar()
    expect(m.el.textContent).toContain('Pedimos tu retiro')
  })

  it('si es el mismo, no se pide nada y no queda una duda', async () => {
    const m = await avisado()
    const ir = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true)
    boton(m.el, 'Es el mismo')!.click()
    await estabilizar()
    m.ctrl.expectNone((r) => r.url.endsWith('/retiros'))
    expect(sessionStorage.length).toBe(0)
    expect(ir).toHaveBeenCalledWith('/billetera')
  })

  it('si dijo que es otro y la respuesta se pierde, el reintento manda lo mismo y muestra el retiro hecho', async () => {
    const m = await avisado()
    boton(m.el, 'Es otro')!.click()
    await estabilizar()
    const perdido = pedido(m.ctrl, 'POST', RETIROS)
    fallar(perdido, 503, error('AP-CU00-03'))
    await estabilizar()
    boton(m.el, 'Confirmar retiro')!.click()
    await estabilizar()
    const otraVez = pedido(m.ctrl, 'POST', RETIROS)
    expect(claveDe(otraVez)).toBe(m.clave)
    expect(otraVez.request.body).toEqual(perdido.request.body)
    otraVez.flush(retiro)
    await estabilizar()
    expect(m.el.textContent).toContain('Pedimos tu retiro')
    expect(sessionStorage.length).toBe(0)
  })

  it('después de recargar, el reintento sigue diciendo que es otro', async () => {
    const m = await avisado()
    boton(m.el, 'Es otro')!.click()
    await estabilizar()
    fallar(pedido(m.ctrl, 'POST', RETIROS), 503, error('AP-CU00-03'))
    await estabilizar()
    TestBed.resetTestingModule()
    const n = await montar()
    boton(n.el, 'Continuar')!.click()
    await estabilizar()
    pedido(n.ctrl, 'POST', DESAFIOS).flush(desafio)
    await estabilizar()
    await escribirCodigo(n.el, '654321')
    boton(n.el, 'Confirmar retiro')?.click()
    await estabilizar()
    pedido(n.ctrl, 'POST', VERIFICACION).flush(evidencia)
    await estabilizar()
    const otraVez = pedido(n.ctrl, 'POST', RETIROS)
    expect(claveDe(otraVez)).toBe(m.clave)
    expect(otraVez.request.body.esOtro).toBe(true)
  })

  it('al preguntar, el foco va al título de la pregunta; al contestar, no se pierde', async () => {
    const m = await montar()
    document.body.append(m.el)
    fallar(await primerPedido(m), 422, error('AP-CU11-25', { estado: 'EN_PROCESO' }))
    await estabilizar()
    expect(document.activeElement?.textContent).toBe('¿Es otro retiro?')
    boton(m.el, 'Es otro')!.click()
    await estabilizar()
    expect(document.activeElement?.id).toBe('titulo-codigo')
    m.el.remove()
  })
})
