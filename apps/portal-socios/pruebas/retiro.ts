import { TestBed } from '@angular/core/testing'
import { expect } from 'vitest'
import type { Rol } from '../src/app/nucleo/roles'
import { VistaDeRetiro } from '../src/app/rutas/retirar/vista-de-retiro'
import { SOCIO_A } from './doble/comunes'
import { billetera, desafio } from './doble/nucleo'
import { configurar, estabilizar, pedido, socioFijo } from './entorno'

/** Los pasos del retiro que comparten sus pruebas. */
export const BILLETERA = `/billeteras-de-socio/${SOCIO_A}`
export const RETIROS = `${BILLETERA}/retiros`
export const DESAFIOS = '/sesiones/desafios'
export const VERIFICACION = `${DESAFIOS}/${desafio.desafioId}/verificacion`

/** Lo que confirma el código de esos 500,00: lo que está en pantalla. La clave es la del retiro, y se mira en cada prueba. */
export const LIGADURA = { cuentaBilleteraId: billetera.ok.cuentaBilleteraId, instrumentoDestinoId: billetera.ok.cuentaBancaria.instrumentoId, monto: '500.00', moneda: 'BOB' }

export async function montar(b: object | null = billetera.ok, rol: Rol = 'ADMIN', habilitados = true) {
  const ctrl = configurar({ providers: [socioFijo(rol, habilitados)] })
  const f = TestBed.createComponent(VistaDeRetiro)
  await estabilizar()
  if (b) pedido(ctrl, 'GET', BILLETERA).flush(b)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement, vista: f.componentInstance }
}
export const boton = (el: Element, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.trim().startsWith(texto)) as HTMLButtonElement | undefined
export async function escribirMonto(el: HTMLElement, valor: string) {
  const input = el.querySelector<HTMLInputElement>('ap-campo-monto input')!
  input.value = valor
  input.dispatchEvent(new Event('input'))
  await estabilizar()
}
export async function escribirCodigo(el: HTMLElement, codigo: string) {
  const inputs = [...el.querySelectorAll<HTMLInputElement>('ap-campo-otp input')]
  if (inputs.length === 1) {
    inputs[0]!.value = codigo
    inputs[0]!.dispatchEvent(new Event('input'))
  } else codigo.split('').forEach((d, i) => { inputs[i]!.value = d; inputs[i]!.dispatchEvent(new Event('input')) })
  await estabilizar()
}
/** Paso 1 con 500,00 → desafío abierto → paso 2. */
export async function hastaElCodigo(el: HTMLElement, ctrl: ReturnType<typeof configurar>) {
  await escribirMonto(el, '500,00')
  boton(el, 'Continuar')!.click()
  await estabilizar()
  const req = pedido(ctrl, 'POST', DESAFIOS)
  expect(req.request.body).toEqual({ proposito: 'RETIRO', ligadura: { ...LIGADURA, claveIdempotencia: expect.stringMatching(/^[0-9a-f-]{36}$/) } })
  req.flush(desafio)
  await estabilizar()
  return req.request
}
