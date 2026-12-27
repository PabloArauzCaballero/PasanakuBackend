import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { expect } from 'vitest'

/**
 * Ayudantes de prueba de P-25 **contra doble** de entregas 2.10.0 (EJEC-10, sin integrar) e identidad (el acto
 * `VERIFICAR_CUENTA_DESTINO` todavía no está en el enum integrado). Datos SINTÉTICOS (regla 97.6).
 */
export const GW = 'http://gw/api/v1'
export const CUENTA = 'c0ffee00-1111-4222-8333-444455556666'
export const URL = `${GW}/cuentas-bancarias/${CUENTA}/verificacion-operador`
export const CODIGO = '123456'
export const EVIDENCIA = 'v2.'.padEnd(40, 'c')
export const MOTIVO = 'Extracto del banco a nombre del titular'

export function firmarCuenta(http: HttpTestingController): void {
  const desafio = http.expectOne(`${GW}/sesiones/desafios`)
  expect(desafio.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-entregas', acto: 'VERIFICAR_CUENTA_DESTINO', recurso: CUENTA })
  desafio.flush({ desafioId: 'd1', expiraEn: '2026-12-03T10:05:00Z' })
  const verificacion = http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`)
  expect(verificacion.request.body).toEqual({ factor: { tipo: 'TOTP', valor: CODIGO } })
  verificacion.flush({ evidencia: EVIDENCIA, expiraEn: '2026-12-03T10:05:00Z', jti: 'j1' })
}

export const HUELLA = 'a1'.repeat(32)
export const vista = { cuentaId: CUENTA, numeroEnmascarado: '****6677', entidadFinanciera: 'Banco de prueba', tipoCuenta: 'AHORRO', moneda: 'BOB', estado: 'PENDIENTE', huella: HUELLA } as const

/** Escribe la cuenta y mira sus datos, como la persona. */
export async function mirar(f: ComponentFixture<unknown>, http: HttpTestingController, cuenta: string = CUENTA, datos: object = vista): Promise<void> {
  llenar(f, { cuenta })
  boton(f.nativeElement as HTMLElement, 'Ver la cuenta')!.click()
  const r = http.expectOne(URL)
  expect(r.request.method).toBe('GET')
  r.flush(datos)
  await f.whenStable()
  f.detectChanges()
}

const escribirEn = (i: HTMLInputElement | HTMLTextAreaElement, v: string) => {
  i.value = v
  i.dispatchEvent(new Event('input'))
}

/** Llena el formulario como lo haría la persona (por el DOM). */
export function llenar(f: ComponentFixture<unknown>, datos: { cuenta?: string; decision?: 'VERIFICADA' | 'RECHAZADA'; motivo?: string; codigo?: string }): void {
  const el = f.nativeElement as HTMLElement
  if (datos.cuenta !== undefined) escribirEn(el.querySelector('ap-campo input') as HTMLInputElement, datos.cuenta)
  if (datos.decision) (el.querySelector(`input[type=radio][value=${datos.decision}]`) as HTMLInputElement).click()
  if (datos.motivo !== undefined) escribirEn(el.querySelector('textarea') as HTMLTextAreaElement, datos.motivo)
  if (datos.codigo !== undefined) escribirEn(el.querySelector('ap-campo-otp input') as HTMLInputElement, datos.codigo)
  f.detectChanges()
}

export const boton = (el: HTMLElement, texto: string) => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === texto) as HTMLButtonElement | undefined
