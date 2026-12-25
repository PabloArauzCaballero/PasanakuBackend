import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { error, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { ventas } from '../../../../pruebas/doble/publicidad'
import { leerCodigo, seEntrega, vencida } from './dominio/entrega'
import { VistaDeVentas } from './vista-de-ventas'

const VENTA = ventas.ok.items[0]!
const RUTA = `/socios/${SOCIO_A}/ventas`

async function abrirEntrega() {
  const ctrl = configurar({ providers: [socioFijo('VENTAS')] })
  const el = TestBed.createComponent(VistaDeVentas).nativeElement as HTMLElement
  await estabilizar()
  pedido(ctrl, 'GET', RUTA).flush(ventas.ok)
  await estabilizar()
  boton(el, 'Confirmar entrega de')!.click()
  await estabilizar()
  return { ctrl, el }
}
const boton = (el: Element, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.replace(/\s+/g, ' ').trim().startsWith(texto))
const dialogo = (el: Element) => el.querySelector('dialog')!
async function enviar(el: HTMLElement, codigo: string) {
  const campo = dialogo(el).querySelector('input')!
  campo.value = codigo
  campo.dispatchEvent(new Event('input'))
  await estabilizar()
  dialogo(el).querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
  await estabilizar()
}

describe('Confirmar una entrega (CU-160)', () => {
  it('solo la venta retenida y en plazo ofrece confirmar; dice hasta cuándo y dónde se retira', async () => {
    const { el } = await abrirEntrega()
    expect([...el.querySelectorAll('tbody button')]).toHaveLength(1)
    expect(el.querySelector('tbody')!.textContent).toContain('Entregá antes del')
    expect(el.querySelector('tbody')!.textContent).toContain('Retira en Centro')
    const pasada = { ...VENTA, venceEn: '2020-01-01T00:00:00Z' }
    expect([vencida(pasada), seEntrega(pasada), seEntrega(VENTA)]).toEqual([true, false, true])
  })

  it('manda el código con Idempotency-Key, no lo pone en la URL, avisa que cobró y recarga', async () => {
    const { ctrl, el } = await abrirEntrega()
    await enviar(el, '1234 5678')
    const req = pedido(ctrl, 'POST', `${RUTA}/${VENTA.compraId}/entrega`)
    expect(req.request.body).toEqual({ codigo: '12345678' })
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
    expect(req.request.urlWithParams).not.toContain('12345678')
    await enviar(el, '1234 5678')
    ctrl.expectNone((r) => r.method === 'POST' && r !== req.request)
    req.flush({ ...VENTA, estado: 'PAGADA' })
    await estabilizar()
    expect(el.textContent).toContain('el pago ya está en tu billetera')
    pedido(ctrl, 'GET', RUTA).flush(ventas.ok)
  })

  it('código incorrecto: el error va junto al campo con los intentos que quedan y lo escrito se conserva', async () => {
    const { ctrl, el } = await abrirEntrega()
    await enviar(el, '11111111')
    fallar(pedido(ctrl, 'POST', `${RUTA}/${VENTA.compraId}/entrega`), 422, error('AP-CU160-02', { intentosRestantes: 1 }))
    await estabilizar()
    const campo = dialogo(el).querySelector('input')!
    expect(campo.getAttribute('aria-invalid')).toBe('true')
    expect(dialogo(el).textContent).toContain('Ese código no coincide')
    expect(dialogo(el).textContent).toContain('Queda 1 intento.')
    expect(campo.value).toBe('11111111')
  })

  it('núcleo caído (503 AP-CU139-09): la entrega quedó confirmada y se dice que el pago se completa solo', async () => {
    const { ctrl, el } = await abrirEntrega()
    await enviar(el, '12345678')
    fallar(pedido(ctrl, 'POST', `${RUTA}/${VENTA.compraId}/entrega`), 503, error('AP-CU139-09'))
    await estabilizar()
    expect(el.textContent).toContain('El pago se está completando: lo reintentamos solos')
    pedido(ctrl, 'GET', RUTA).flush(ventas.ok)
  })

  it('sin respuesta: el reintento usa la misma clave (no paga dos veces)', async () => {
    const { ctrl, el } = await abrirEntrega()
    await enviar(el, '12345678')
    const uno = pedido(ctrl, 'POST', `${RUTA}/${VENTA.compraId}/entrega`)
    const clave = uno.request.headers.get('Idempotency-Key')
    uno.error(new ProgressEvent('error'), { status: 0 })
    await estabilizar()
    expect(dialogo(el).textContent).toContain('Lo que escribiste sigue acá')
    await enviar(el, '12345678')
    expect(pedido(ctrl, 'POST', `${RUTA}/${VENTA.compraId}/entrega`).request.headers.get('Idempotency-Key')).toBe(clave)
  })

  it('lee los dígitos, el QR de esta compra, y rechaza el de otra y lo incompleto sin llamar al servidor', async () => {
    const qr = `APORTAYA:ENTREGA:1:${VENTA.compraId}:00000007`
    expect(leerCodigo(' 0000-0007 ', VENTA.compraId)).toEqual({ codigo: '00000007' })
    expect(leerCodigo(qr, VENTA.compraId)).toEqual({ codigo: qr })
    expect(leerCodigo(qr, SOCIO_A)).toEqual({ falta: expect.stringContaining('otra compra') })
    const { ctrl, el } = await abrirEntrega()
    await enviar(el, '1234')
    expect(dialogo(el).textContent).toContain('Escribí los 8 dígitos')
    ctrl.expectNone((r) => r.method === 'POST')
  })
})
