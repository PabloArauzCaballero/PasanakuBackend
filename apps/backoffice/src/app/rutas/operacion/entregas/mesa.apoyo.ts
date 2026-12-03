import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting, type TestRequest } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { ComponentFixture, TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'

/**
 * Montaje compartido de las pruebas de la mesa de entrega: **UI contra HTTP simulado** (doble del contrato
 * `entregas.yaml` 2.2.0, datos SINTÉTICOS). No prueba la integración con `entregas`. Solo lo importan specs.
 */
export const GW = 'http://gw/api/v1'
export const U = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`
export const ENTREGA = U(99)
export const dinero = (monto: string, moneda = 'BOB') => ({ monto, moneda })
export const FONDEO = { entregaId: ENTREGA, fondeoId: U(98), estado: 'FONDEADO', pozo: dinero('1200.00'), confirmado: dinero('1200.00'), cubiertoMutual: dinero('0.00'), cubiertoEmpresa: dinero('0.00'), pendiente: dinero('0.00'), esNuevo: true }
export const sinRespuesta = (r: TestRequest) => r.error(new ProgressEvent('error'), { status: 0, statusText: '' })
export const rechazo = (r: TestRequest, status: number, codigo: string) => r.flush({ codigo, mensaje: 'CRUDO-DEL-SERVIDOR', trazaId: 't' }, { status, statusText: 'x' })
export const texto = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).textContent ?? ''

/** Configura TestBed y abre una sesión con los dos permisos de la mesa (el sujeto es `U(1)`). */
export function prepararMesa(permisos: string[] = ['ENTREGA_EJECUTAR', 'ENTREGA_AUTORIZAR']): { http: HttpTestingController; sesion: Sesion } {
  olvidarIntentos()
  TestBed.configureTestingModule({
    providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
  })
  const sesion = TestBed.inject(Sesion)
  sesion.abrir('t', permisos, 'TESORERIA', U(1))
  return { http: TestBed.inject(HttpTestingController), sesion }
}
