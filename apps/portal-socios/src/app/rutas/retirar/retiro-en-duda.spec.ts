import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { estabilizar, fallar, pedido } from '../../../../pruebas/entorno'
import { error } from '../../../../pruebas/doble/comunes'
import { billetera, desafio, evidencia, retiro } from '../../../../pruebas/doble/nucleo'
import { BILLETERA, DESAFIOS, RETIROS, VERIFICACION, boton, escribirCodigo, hastaElCodigo, montar } from '../../../../pruebas/retiro'
import { VistaDeRetiro } from './vista-de-retiro'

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

describe('Un retiro en duda no se convierte en dos (CU-149)', () => {
  it('sin respuesta, después «en proceso» y después hecho: siempre la misma clave, la misma evidencia y el mismo monto', async () => {
    const m = await montar()
    const primero = await primerPedido(m)
    const clave = claveDe(primero)
    primero.error(new ProgressEvent('error'))
    await estabilizar()
    for (const [estado, codigo] of [[409, 'AP-CU00-02'], [503, 'AP-CU00-03'], [503, 'AP-CU00-04'], [409, 'AP-CU11-99']] as const) {
      boton(m.el, 'Confirmar retiro')!.click()
      await estabilizar()
      const otro = pedido(m.ctrl, 'POST', RETIROS)
      expect(claveDe(otro)).toBe(clave)
      fallar(otro, estado, error(codigo))
      await estabilizar()
      expect(m.el.textContent).toContain('no se retira dos veces')
      expect(boton(m.el, 'Cambiar el monto')).toBeUndefined()
    }
    boton(m.el, 'Confirmar retiro')!.click()
    await estabilizar()
    const ultimo = pedido(m.ctrl, 'POST', RETIROS)
    expect(claveDe(ultimo)).toBe(clave)
    expect(ultimo.request.body).toEqual({ monto: { monto: '500.00', moneda: 'BOB' }, evidenciaMfa: evidencia.evidencia })
    ultimo.flush(retiro)
    await estabilizar()
    expect(m.el.textContent).toContain('Pedimos tu retiro')
  })

  it('si la evidencia ya no sirve se pide otro código, pero es el mismo retiro: un código mal escrito tampoco cambia la clave', async () => {
    const m = await montar()
    const primero = await primerPedido(m)
    const clave = claveDe(primero)
    fallar(primero, 503, error('AP-CU00-04'))
    await estabilizar()
    boton(m.el, 'Confirmar retiro')!.click()
    await estabilizar()
    fallar(pedido(m.ctrl, 'POST', RETIROS), 422, error('AP-CU11-07'))
    await estabilizar()
    await escribirCodigo(m.el, '000000')
    boton(m.el, 'Confirmar retiro')?.click()
    await estabilizar()
    pedido(m.ctrl, 'POST', DESAFIOS).flush(desafio)
    await estabilizar()
    fallar(pedido(m.ctrl, 'POST', VERIFICACION), 422, error('AP-CU04-04'))
    await estabilizar()
    await escribirCodigo(m.el, '654321')
    boton(m.el, 'Confirmar retiro')?.click()
    await estabilizar()
    pedido(m.ctrl, 'POST', VERIFICACION).flush(evidencia)
    await estabilizar()
    expect(claveDe(pedido(m.ctrl, 'POST', RETIROS))).toBe(clave)
  })

  it('salir y volver: muestra el retiro sin confirmar, no deja cambiar el monto aunque ya no haya saldo, y usa la misma clave', async () => {
    const m = await montar()
    const primero = await primerPedido(m)
    const clave = claveDe(primero)
    fallar(primero, 503, error('AP-CU00-04'))
    await estabilizar()

    const f = TestBed.createComponent(VistaDeRetiro)
    const el = f.nativeElement as HTMLElement
    await estabilizar()
    pedido(m.ctrl, 'GET', BILLETERA).flush({ ...billetera.ok, disponible: { monto: '0.00', moneda: 'BOB' } })
    await estabilizar()
    expect(el.textContent).toContain('Todavía no sabemos si tu retiro anterior se hizo')
    expect(el.querySelector('ap-campo-monto')).toBeNull()
    boton(el, 'Continuar')!.click()
    await estabilizar()
    pedido(m.ctrl, 'POST', DESAFIOS).flush(desafio)
    await estabilizar()
    await escribirCodigo(el, '123456')
    boton(el, 'Confirmar retiro')?.click()
    await estabilizar()
    pedido(m.ctrl, 'POST', VERIFICACION).flush(evidencia)
    await estabilizar()
    const otro = pedido(m.ctrl, 'POST', RETIROS)
    expect(claveDe(otro)).toBe(clave)
    expect(otro.request.body.monto).toEqual({ monto: '500.00', moneda: 'BOB' })
    otro.flush(retiro)
    await estabilizar()
    expect(el.textContent).toContain('Pedimos tu retiro')
  })

  it('un rechazo que el servidor nombra sí termina ese retiro: el siguiente es otro', async () => {
    const m = await montar()
    const primero = await primerPedido(m)
    const clave = claveDe(primero)
    fallar(primero, 422, error('AP-CU11-01'))
    await estabilizar()
    expect(m.el.querySelector('ap-campo-monto')).not.toBeNull()
    expect(claveDe(await primerPedido(m))).not.toBe(clave)
  })
})
