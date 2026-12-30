import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { ComponentFixture, TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor } from '../../../nucleo/idempotencia.interceptor'
import type { CotizacionManual, CotizacionesDelDolar } from '../dominio/cu30-cotizacion-del-dolar'
import { PantallaDeCotizacionDelDolar } from './pantalla-de-cotizacion-del-dolar'

/** Condición 102 · contra un doble HTTP con la forma de tarifas 6.4.0 (correcto, límite e inválido). Datos sintéticos. */
export const GW = 'http://gw/api/v1'
export const URL = `${GW}/tarifas/cotizaciones-del-dolar`
export const SIN_MEDIR = `${GW}/uif/operaciones/sin-cotizacion`
export const manual = (cambios: object = {}) => ({ id: 'c-1', fecha: '2026-12-24', bolivianosPorDolar: '6.970000', fuenteNombre: 'Boletín impreso', fuenteUrl: 'https://ejemplo.invalid/b', estado: 'PEDIDA', pedidaPor: 'p-1', pedidaEn: '2026-12-24T12:00:00Z', laPediVos: false, exigeMotivo: false, ...cambios }) as unknown as CotizacionManual
export const datos = (cargadas: CotizacionManual[], sirveHasta = '2999-01-01') => ({ oficial: { fecha: '2026-12-20', bolivianosPorDolar: '12.10', sirveHasta }, cargadas }) as CotizacionesDelDolar

export function preparar(): HttpTestingController {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
  return TestBed.inject(HttpTestingController)
}

export async function estable(f: ComponentFixture<unknown>): Promise<void> {
  await f.whenStable()
  f.detectChanges()
}
export async function montar(d: CotizacionesDelDolar, sinMedir: object = { total: 0, dias: [] }): Promise<ComponentFixture<PantallaDeCotizacionDelDolar>> {
  const http = TestBed.inject(HttpTestingController)
  const f = TestBed.createComponent(PantallaDeCotizacionDelDolar)
  f.detectChanges()
  http.expectOne(URL).flush(d)
  http.expectOne(SIN_MEDIR).flush(sinMedir)
  await estable(f)
  return f
}
export const raiz = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
export const texto = (f: ComponentFixture<unknown>) => raiz(f).textContent ?? ''
export const boton = (f: ComponentFixture<unknown>, nombre: string) => [...raiz(f).querySelectorAll('button')].filter((b) => b.textContent?.trim() === nombre)
export async function tocar(f: ComponentFixture<unknown>, nombre: string, cual = 0): Promise<void> {
  boton(f, nombre)[cual]!.click()
  await estable(f)
}
export async function escribir(f: ComponentFixture<unknown>, etiqueta: string, valor: string): Promise<void> {
  const label = [...raiz(f).querySelectorAll('label')].find((l) => l.textContent?.includes(etiqueta))!
  const campo = raiz(f).querySelector<HTMLInputElement | HTMLTextAreaElement>(`#${label.htmlFor}`)!
  campo.value = valor
  campo.dispatchEvent(new Event('input'))
  await estable(f)
}
