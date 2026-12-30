import { describe, expect, it } from 'vitest'
import { estabilizar, fallar, pedido } from '../../../../../pruebas/entorno'
import { error } from '../../../../../pruebas/doble/comunes'
import { billetera, desafio, evidencia, retiro } from '../../../../../pruebas/doble/nucleo'
import { BILLETERA, DESAFIOS, LIGADURA, RETIROS, VERIFICACION, boton, escribirCodigo, escribirMonto, hastaElCodigo, montar } from '../../../../../pruebas/retiro'

type Montado = Awaited<ReturnType<typeof montar>>
const claveDe = (r: { request: { headers: { get(n: string): string | null } } }) => r.request.headers.get('Idempotency-Key')

async function confirmarCon({ el }: Montado, codigo: string) {
  await escribirCodigo(el, codigo)
  boton(el, 'Confirmar retiro')?.click()
  await estabilizar()
}

describe('El código confirma este retiro (cuenta, destino, monto y clave)', () => {
  it('lo que confirma el código es lo que se ve y se pide: la misma cuenta, el mismo monto y la misma clave que el retiro', async () => {
    const m = await montar()
    const abierto = await hastaElCodigo(m.el, m.ctrl)
    await confirmarCon(m, '123456')
    pedido(m.ctrl, 'POST', VERIFICACION).flush(evidencia)
    await estabilizar()
    const pedida = pedido(m.ctrl, 'POST', RETIROS)
    expect(abierto.body.ligadura).toEqual({ ...LIGADURA, claveIdempotencia: claveDe(pedida) })
    expect(pedida.request.body.monto).toEqual({ monto: LIGADURA.monto, moneda: LIGADURA.moneda })
  })

  it('cambiar el monto pide otro código, para el monto nuevo', async () => {
    const m = await montar()
    await hastaElCodigo(m.el, m.ctrl)
    boton(m.el, 'Cambiar el monto')!.click()
    await estabilizar()
    await escribirMonto(m.el, '20,00')
    boton(m.el, 'Continuar')!.click()
    await estabilizar()
    expect(pedido(m.ctrl, 'POST', DESAFIOS).request.body.ligadura).toMatchObject({ ...LIGADURA, monto: '20.00' })
  })

  it('después de un retiro hecho, el siguiente lleva su propia clave y su propio código', async () => {
    const m = await montar()
    const primero = await hastaElCodigo(m.el, m.ctrl)
    await confirmarCon(m, '123456')
    pedido(m.ctrl, 'POST', VERIFICACION).flush(evidencia)
    await estabilizar()
    pedido(m.ctrl, 'POST', RETIROS).flush(retiro)
    await estabilizar()
    pedido(m.ctrl, 'GET', BILLETERA).flush(billetera.ok)
    await estabilizar()
    boton(m.el, 'Hacer otro retiro')!.click()
    await estabilizar()
    pedido(m.ctrl, 'GET', BILLETERA).flush(billetera.ok)
    await estabilizar()
    const segundo = await hastaElCodigo(m.el, m.ctrl)
    expect(segundo.body.ligadura.claveIdempotencia).not.toBe(primero.body.ligadura.claveIdempotencia)
  })

  it('si la confirmación no se acepta, vuelve a leer la cuenta y el código nuevo es para la que se ve ahora', async () => {
    const m = await montar()
    const abierto = await hastaElCodigo(m.el, m.ctrl)
    await confirmarCon(m, '123456')
    pedido(m.ctrl, 'POST', VERIFICACION).flush(evidencia)
    await estabilizar()
    fallar(pedido(m.ctrl, 'POST', RETIROS), 422, error('AP-CU11-07'))
    await estabilizar()
    const otra = { ...billetera.ok.cuentaBancaria, instrumentoId: '66660000-0000-4000-8000-000000000009', enmascarado: '****9876' }
    pedido(m.ctrl, 'GET', BILLETERA).flush({ ...billetera.ok, cuentaBancaria: otra })
    await estabilizar()
    expect(m.el.textContent).toContain('9876')
    await confirmarCon(m, '654321')
    const nuevo = pedido(m.ctrl, 'POST', DESAFIOS)
    expect(nuevo.request.body.ligadura).toEqual({ ...abierto.body.ligadura, instrumentoDestinoId: otra.instrumentoId })
    nuevo.flush(desafio)
  })

  it('si la cuenta de destino cambia mientras se confirma, ese código no sale: se avisa y se pide otro', async () => {
    const m = await montar()
    await hastaElCodigo(m.el, m.ctrl)
    const otra = { ...billetera.ok.cuentaBancaria, instrumentoId: '66660000-0000-4000-8000-000000000009' }
    m.vista.billetera.set({ ...billetera.ok, cuentaBancaria: otra })
    await estabilizar()
    await escribirCodigo(m.el, '123456')
    m.ctrl.expectNone((r) => r.url.endsWith(VERIFICACION))
    m.ctrl.expectNone((r) => r.url.endsWith(RETIROS))
    expect(m.el.textContent).toContain('La cuenta del negocio cambió mientras confirmabas')
  })

  it('un desafío vencido (AP-CU04-08) no traba el retiro: el próximo código va con uno nuevo', async () => {
    const m = await montar()
    await hastaElCodigo(m.el, m.ctrl)
    await confirmarCon(m, '123456')
    fallar(pedido(m.ctrl, 'POST', VERIFICACION), 422, error('AP-CU04-08'))
    await estabilizar()
    expect(m.el.querySelector('ap-campo-otp')!.textContent).toContain('Escribí un código nuevo')
    await confirmarCon(m, '654321')
    pedido(m.ctrl, 'POST', DESAFIOS)
  })

  it('sin billetera no se abre ningún código: lo dice', async () => {
    const m = await montar({ ...billetera.ok, cuentaBilleteraId: null })
    await escribirMonto(m.el, '500,00')
    boton(m.el, 'Continuar')!.click()
    await estabilizar()
    m.ctrl.expectNone((r) => r.url.endsWith(DESAFIOS))
    expect(m.el.textContent).toContain('Todavía no hay una cuenta del negocio')
  })
})
