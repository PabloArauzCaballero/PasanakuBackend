import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import { describe, expect, it, vi } from 'vitest'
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

  it('recargar la página no pierde la duda: queda escrita antes de enviar, y sin el código, la evidencia ni la cuenta', async () => {
    const m = await montar()
    const primero = await primerPedido(m) // sigue viajando: se recarga sin respuesta
    const clave = claveDe(primero)
    const escrito = JSON.stringify({ ...sessionStorage })
    expect(escrito).toContain(clave!)
    expect(escrito).not.toContain(evidencia.evidencia)
    expect(escrito).not.toContain('123456')
    expect(escrito).not.toContain('4321')

    TestBed.resetTestingModule()
    const otra = await montar()
    expect(otra.el.textContent).toContain('Todavía no sabemos si tu retiro anterior se hizo')
    boton(otra.el, 'Continuar')!.click()
    await estabilizar()
    pedido(otra.ctrl, 'POST', DESAFIOS).flush(desafio)
    await estabilizar()
    await escribirCodigo(otra.el, '123456')
    boton(otra.el, 'Confirmar retiro')?.click()
    await estabilizar()
    pedido(otra.ctrl, 'POST', VERIFICACION).flush(evidencia)
    await estabilizar()
    const pedidoDeNuevo = pedido(otra.ctrl, 'POST', RETIROS)
    expect(claveDe(pedidoDeNuevo)).toBe(clave)
    pedidoDeNuevo.flush(retiro)
    await estabilizar()
    expect(sessionStorage.length).toBe(0)
  })

  it('si el servidor no acepta otra evidencia con la misma clave (409 AP-CU00-01), manda a Billetera y no ofrece otro', async () => {
    const m = await montar()
    const primero = await primerPedido(m)
    const clave = claveDe(primero)
    primero.error(new ProgressEvent('error'))
    await estabilizar()
    boton(m.el, 'Confirmar retiro')!.click()
    await estabilizar()
    fallar(pedido(m.ctrl, 'POST', RETIROS), 409, error('AP-CU00-01'))
    await estabilizar()
    expect(m.el.textContent).toContain('ya haya quedado registrado')
    expect(m.el.textContent).not.toContain('Actualizá la pantalla')
    expect(boton(m.el, 'Cambiar el monto')).toBeUndefined()
    boton(m.el, 'Confirmar retiro')!.click()
    await estabilizar()
    expect(claveDe(pedido(m.ctrl, 'POST', RETIROS))).toBe(clave)
  })

  it('con un retiro en duda, lo que el servidor mira antes que la clave no la suelta; sin duda, sí', async () => {
    for (const [conDuda, estado, codigo] of [[true, 409, 'AP-CU149-03'], [false, 409, 'AP-CU149-03'], [true, 404, 'AP-VAL-05'], [true, 400, 'AP-VAL-02'], [false, 400, 'AP-VAL-02']] as const) {
      TestBed.resetTestingModule()
      sessionStorage.clear()
      const m = await montar()
      let r = await primerPedido(m)
      const clave = claveDe(r)
      if (conDuda) {
        r.error(new ProgressEvent('error'))
        await estabilizar()
        boton(m.el, 'Confirmar retiro')!.click()
        await estabilizar()
        r = pedido(m.ctrl, 'POST', RETIROS)
      }
      fallar(r, estado, error(codigo))
      await estabilizar()
      expect(boton(m.el, 'Cambiar el monto') === undefined).toBe(conDuda)
      expect(JSON.stringify({ ...sessionStorage }).includes(clave!)).toBe(conDuda)
    }
  })

  it('un primer envío que no llegó a pedir nada (sesión, permiso, código usado) no deja una duda', async () => {
    const m = await montar()
    fallar(await primerPedido(m), 403, error('AP-SEG-01'))
    await estabilizar()
    expect(sessionStorage.length).toBe(0)
    expect(boton(m.el, 'Cambiar el monto')).toBeDefined()
  })

  describe('ya hay un retiro igual (422 AP-CU11-25)', () => {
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
