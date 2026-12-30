import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, withComponentInputBinding } from '@angular/router'
import { RouterTestingHarness } from '@angular/router/testing'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { trazaInterceptor } from '../../../nucleo/traza.interceptor'
import type { AsientoDelMayor, MovimientoContable } from '../dominio/cu192-libro'

/** Montaje de las pantallas del libro con el router y las guardias reales, contra HTTP simulado (doble declarado, regla 65). Datos sintéticos. */
export const LIBRO = 'http://gw/api/v1/contabilidad'
export const LECTOR = ['CONTABILIDAD_LIBRO_LEER', 'CONTABILIDAD_ERP_COBRAR']
const id = (n: number) => `aaaaaaaa-0000-4000-8000-${String(n).padStart(12, '0')}`
export { id }

export function asiento(n: number, cambios: Partial<Record<keyof AsientoDelMayor, unknown>> = {}): AsientoDelMayor {
  return {
    asientoId: id(n), numero: n, fecha: '2026-12-10T12:00:00Z', glosa: `Detalle ${n}`, origenTipo: 'BILLETERA', origenId: id(900 + n), grupoId: null,
    estado: 'CONFIRMADO', situacion: 'VIGENTE', reversaDe: null, reversadoPor: null, moneda: 'BOB', totalDebe: '100.00', totalHaber: '100.00', cuadra: true,
    totales: [{ moneda: 'BOB', debe: '100.00', haber: '100.00' }],
    operacion: { clase: 'RECARGA', operacionId: id(500 + n), transaccionId: id(900 + n), tipoDeMovimiento: 'RECARGA' },
    lineas: [
      { cuentaCodigo: '1.1.01', cuentaNombre: 'Bancos', debe: '100.00', haber: '0.00', moneda: 'BOB' },
      { cuentaCodigo: '2.1.01', cuentaNombre: 'Saldos de usuarios', debe: '0.00', haber: '100.00', moneda: 'BOB' },
    ],
    ...cambios,
  } as unknown as AsientoDelMayor
}

export function movimiento(n: number, cambios: Partial<Record<keyof MovimientoContable, unknown>> = {}): MovimientoContable {
  return {
    transaccionId: id(n), secuencia: n, tipo: 'RETIRO', importe: { monto: '35.00', moneda: 'BOB' }, ocurridoEn: '2026-12-10T12:00:00Z',
    situacion: 'SIN_ASIENTO', clase: 'RETIRO', operacionId: id(500 + n), asiento: null, ...cambios,
  } as unknown as MovimientoContable
}

export async function abrir(url: string, permisos: string[] = LECTOR, sujeto: string | null = null): Promise<{ http: HttpTestingController; h: RouterTestingHarness; el: () => HTMLElement; asentar: () => Promise<void> }> {
  if (!Element.prototype.scrollTo) Element.prototype.scrollTo = () => {}
  const { rutasContabilidad } = await import('../contabilidad.routes')
  TestBed.configureTestingModule({
    providers: [
      provideZonelessChangeDetection(),
      provideRouter([{ path: 'contabilidad', children: rutasContabilidad }, { path: '**', children: [] }], withComponentInputBinding()),
      provideHttpClient(withInterceptors([trazaInterceptor, erroresInterceptor])),
      provideHttpClientTesting(),
      { provide: GATEWAY, useValue: 'http://gw/api/v1' },
    ],
  })
  TestBed.inject(Sesion).abrir('t', permisos, 'operador', sujeto)
  const h = await RouterTestingHarness.create()
  await h.navigateByUrl(url)
  const asentar = async () => {
    for (let i = 0; i < 3; i++) {
      await new Promise((r) => setTimeout(r, 0))
      h.detectChanges()
    }
  }
  await asentar()
  return { http: TestBed.inject(HttpTestingController), h, el: () => h.routeNativeElement as HTMLElement, asentar }
}

export const enlaces = (el: HTMLElement): string[] => [...el.querySelectorAll('a')].map((a) => a.getAttribute('href') ?? '')
export const boton = (el: HTMLElement, texto: string): HTMLButtonElement | undefined => [...el.querySelectorAll('button')].find((b) => b.textContent?.trim() === texto)
