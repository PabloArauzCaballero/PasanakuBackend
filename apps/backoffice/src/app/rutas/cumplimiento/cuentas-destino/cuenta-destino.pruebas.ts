import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { expect } from 'vitest'
import { CuentaPorVerificarEstadoEnum, CuentaPorVerificarTipoCuentaEnum } from 'clientes/angular/entregas/model/cuentaPorVerificar'
import type { CuentaPorVerificar } from './dominio/cuentas-por-verificar'

/**
 * Ayudantes de prueba de P-25 **contra doble** de entregas 2.10.0 (EJEC-10, sin integrar) e identidad (el acto
 * `VERIFICAR_CUENTA_DESTINO` todavía no está en el enum integrado). Datos SINTÉTICOS (regla 97.6).
 */
export const GW = 'http://gw/api/v1'
export const CUENTA = 'c0ffee00-1111-4222-8333-444455556666'
export const FILA: CuentaPorVerificar = {
  cuentaId: CUENTA, estado: CuentaPorVerificarEstadoEnum.Pendiente, entidadFinanciera: 'Banco de prueba', tipoCuenta: CuentaPorVerificarTipoCuentaEnum.Ahorro, moneda: 'BOB', numeroEnmascarado: '******6677',
  titularNombre: 'Titular Sintético', enEsperaDesde: '2026-12-20T12:00:00Z',
}
export const URL_LISTA = `${GW}/cuentas-bancarias/por-verificar`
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

const escribirEn = (i: HTMLInputElement | HTMLTextAreaElement, v: string) => {
  i.value = v
  i.dispatchEvent(new Event('input'))
}

/** Llena el formulario como lo haría la persona (por el DOM). */
export function llenar(f: ComponentFixture<unknown>, datos: { decision?: 'VERIFICADA' | 'RECHAZADA'; motivo?: string; codigo?: string }): void {
  const el = f.nativeElement as HTMLElement
  if (datos.decision) (el.querySelector(`input[type=radio][value=${datos.decision}]`) as HTMLInputElement).click()
  if (datos.motivo !== undefined) escribirEn(el.querySelector('textarea') as HTMLTextAreaElement, datos.motivo)
  if (datos.codigo !== undefined) escribirEn(el.querySelector('ap-campo-otp input') as HTMLInputElement, datos.codigo)
  f.detectChanges()
}

export const boton = (el: HTMLElement, texto: string) => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === texto) as HTMLButtonElement | undefined
