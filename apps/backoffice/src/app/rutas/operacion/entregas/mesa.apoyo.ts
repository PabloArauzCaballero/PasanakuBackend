import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting, type TestRequest } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { ComponentFixture, TestBed } from '@angular/core/testing'
import { expect } from 'vitest'
import { provideRouter } from '@angular/router'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'

/**
 * Montaje compartido de las pruebas de la mesa de entrega: **UI contra HTTP simulado** (doble del contrato
 * `entregas.yaml` 2.2.0 integrado y 2.10.0 de EJEC-10 para la lectura y la firma, datos SINTÉTICOS). No prueba la integración con `entregas`. Solo lo importan specs.
 */
export const GW = 'http://gw/api/v1'
export const U = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`
export const ENTREGA = U(99)
export const dinero = (monto: string, moneda = 'BOB') => ({ monto, moneda })
export const FONDEO = { entregaId: ENTREGA, fondeoId: U(98), estado: 'FONDEADO', pozo: dinero('1200.00'), confirmado: dinero('1200.00'), cubiertoMutual: dinero('0.00'), cubiertoEmpresa: dinero('0.00'), pendiente: dinero('0.00'), esNuevo: true }
export const sinRespuesta = (r: TestRequest) => r.error(new ProgressEvent('error'), { status: 0, statusText: '' })
export const rechazo = (r: TestRequest, status: number, codigo: string) => r.flush({ codigo, mensaje: 'CRUDO-DEL-SERVIDOR', trazaId: 't' }, { status, statusText: 'x' })
export const texto = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).textContent ?? ''

const DEDUCCION = 2000n // Bs 20,00 en centavos: entero, nunca float (regla 91.1.1)
const comoMonto = (c: bigint) => `${c / 100n}.${String(c % 100n).padStart(2, '0')}`
/** El bruto que explica el neto pedido con una sola línea de deducción; si el neto viene mal formado, bruto = neto. */
const brutoDe = (neto: string) => (/^\d+\.\d{2}$/.test(neto) ? comoMonto(BigInt(neto.replace('.', '')) + DEDUCCION) : neto)
/**
 * B-59 · doble de `consultarEntrega` (`VistaDeEntrega` de entregas 2.10.0, EJEC-10, no integrado). B5 de REV-15: trae
 * los 16 `required` del contrato (no solo los que firma la mesa), con un bruto y una deducción que cuadran con el neto.
 */
export const vista = (neto = '1180.00', extra: Record<string, unknown> = {}) => ({
  entregaId: ENTREGA, estado: 'LISTA_PARA_ENTREGA', grupoId: U(10), periodoId: U(11), turnoId: U(12), cupoId: U(13), beneficiarioId: U(14),
  fechaProgramada: '2026-12-15', metodoDesembolso: 'TRANSFERENCIA_BANCARIA', bruto: dinero(brutoDe(neto)),
  deducciones: [{ tipo: 'COBERTURA', descripcion: 'Devolución de cobertura (sintético)', monto: dinero(comoMonto(DEDUCCION)), esObligatoria: true }],
  totalDeducciones: dinero(comoMonto(DEDUCCION)), neto: dinero(neto), moneda: 'BOB', puedoAutorizar: true, puedoEmitir: true, ...extra,
})
export const CODIGO = '123456'
export const EVIDENCIA = 'v2.'.padEnd(40, 'e')

/** Atiende el desafío atado (identidad 1.2.0 integrada, doble) comprobando la atadura EXACTA: acto, la entrega y su neto. */
export function firmarEntrega(http: HttpTestingController, acto: 'AUTORIZAR_ENTREGA' | 'EMITIR_DESEMBOLSO', monto = '1180.00'): void {
  const d = http.expectOne(`${GW}/sesiones/desafios`)
  expect(d.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-entregas', acto, recurso: ENTREGA, monto, moneda: 'BOB' })
  d.flush({ desafioId: 'd1', expiraEn: 'x' })
  http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ evidencia: EVIDENCIA, expiraEn: 'x', jti: 'j1' })
}

/** La promesa de la consulta no es una tarea que Angular rastree: se deja correr su cadena y recién se mira. */
export async function asentar(f: ComponentFixture<unknown>): Promise<void> {
  await new Promise((listo) => setTimeout(listo, 0))
  await f.whenStable()
  f.detectChanges()
}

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
