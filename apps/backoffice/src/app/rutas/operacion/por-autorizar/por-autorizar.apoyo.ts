import type { TestRequest } from '@angular/common/http/testing'
import { HttpTestingController } from '@angular/common/http/testing'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { asentar, GW, montar } from '../comun/bandeja.apoyo'
import { PantallaPorAutorizar } from './pantalla-por-autorizar'

/** Datos SINTÉTICOS con la forma de los contratos (nucleo-financiero 3.13.0, tarifas 5.5.0, aportes 2.4.0). Backend simulado. */
export const ID = (n: number) => `00000000-0000-4000-8000-0000000000${String(n).padStart(2, '0')}`
export const reverso = (p: object = {}) => ({
  solicitudId: ID(1), transaccionOriginalId: ID(2), tipoDeTransaccion: 'APORTE_A_GRUPO', ocurridaEn: '2026-12-20T15:00:00Z', tipo: 'ERROR_OPERATIVO', motivo: 'Se cobró dos veces la misma cuota.', solicitadaPor: ID(3), solicitadaEn: '2026-12-21T15:00:00Z',
  monto: '300.00', moneda: 'BOB', yaDevuelto: '0.00', queda: '300.00', dejaRestitucion: false, contraAsiento: [{ cuentaCodigo: '2.1.01', cuentaNombre: 'Saldo de grupos', debe: '300.00', haber: '0.00' }, { cuentaCodigo: '2.1.02', cuentaNombre: 'Saldo de personas', debe: '0.00', haber: '300.00' }], ...p,
})
export const comision = (p: object = {}) => ({
  devolucionId: ID(4), devengoId: ID(5), motivo: 'RECLAMO_PROCEDENTE', detalle: 'Reclamo aceptado', forma: 'ABONO_BILLETERA', solicitadaPor: ID(3), solicitadaEn: '2026-12-21T15:00:00Z', monto: '10.00', moneda: 'BOB', cobrado: '18.00', yaDevuelto: '5.00', queda: '13.00', ...p,
})
export const reembolso = (p: object = {}) => ({
  reembolsoId: ID(6), pagoId: ID(7), motivo: 'DUPLICADO', solicitadoPor: ID(3), solicitadoEn: '2026-12-21T15:00:00Z', monto: '40.00', moneda: 'BOB', montoDelPago: '100.00', otrosReembolsos: '35.00', queda: '25.00', ...p,
})
export const RUTAS = { reversos: `${GW}/billetera/reversos/pendientes`, comisiones: `${GW}/comisiones/devoluciones/pendientes`, reembolsos: `${GW}/pagos/reembolsos/pendientes` }

export const pedido = (clase: keyof typeof RUTAS): TestRequest => TestBed.inject(HttpTestingController).expectOne((r) => r.method === 'GET' && r.url === RUTAS[clase])
export async function abrir(cuerpos: Partial<Record<keyof typeof RUTAS, object[]>> = {}): Promise<ComponentFixture<PantallaPorAutorizar>> {
  const f = await montar(PantallaPorAutorizar, ['REVERSO_AUTORIZAR'])
  for (const c of ['reversos', 'comisiones', 'reembolsos'] as const) pedido(c).flush({ items: cuerpos[c] ?? [] })
  await asentar(f)
  return f
}
/** Los botones de las tarjetas: los diálogos cerrados también están en el DOM. */
export const enTarjeta = (f: ComponentFixture<unknown>, nombre: string) =>
  [...(f.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('ap-tarjeta-de-pendiente button')].find((b) => b.textContent?.trim() === nombre)
export const enDialogo = (f: ComponentFixture<unknown>, nombre: string) =>
  [...(f.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('dialog button')].find((b) => b.textContent?.trim() === nombre && b.closest('dialog')?.open)!
