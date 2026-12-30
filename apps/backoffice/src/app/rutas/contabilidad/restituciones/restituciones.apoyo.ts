import { TestBed } from '@angular/core/testing'
import { Sesion } from '../../../nucleo/sesion'
import type { ActoDeRestitucion, Restitucion } from '../dominio/cu245-restituciones'
import { abrir, id, LIBRO } from '../listado/libro.apoyo'

/** Filas sintéticas con la forma del contrato (CU-245). */
export const URL_LISTA = `${LIBRO}/restituciones`
export const YO = id(700)
export const OTRA = id(701)
export const TESORERIA = ['TESORERIA_OPERAR', 'CONTABILIDAD_LIBRO_LEER', 'CONTABILIDAD_ERP_COBRAR']
export const CONTABILIDAD = ['RESTITUCION_AUTORIZAR', 'CONTABILIDAD_LIBRO_LEER']
const bs = (monto: string) => ({ monto, moneda: 'BOB' })

export function acto(n: number, cambios: Partial<Record<keyof ActoDeRestitucion, unknown>> = {}): ActoDeRestitucion {
  return {
    id: id(n), tipo: 'PAGO', importe: bs('40.00'), motivo: `Depositó en ventanilla, recibo ${n}`, comprobante: `recibo ${n}`, recibidoEn: '2026-12-10', estado: 'AUTORIZADO',
    solicitadoPor: OTRA, solicitadoEn: '2026-12-10T12:00:00Z', resueltoPor: id(702), resueltoEn: '2026-12-10T13:00:00Z', asientoId: id(800 + n), cuotas: [], ...cambios,
  } as unknown as ActoDeRestitucion
}

export function restitucion(n: number, cambios: Partial<Record<keyof Restitucion, unknown>> = {}): Restitucion {
  return {
    reversoId: id(n), transaccionOriginalId: id(100 + n), tipoDeTransaccion: 'RECARGA', motivo: `Se cobró dos veces la orden ${n}`, importe: bs('100.00'), falta: bs('100.00'),
    desde: '2026-12-01T12:00:00Z', cerrada: false, acuerdoAlDia: false, sePuedeCobrar: true, sePuedeAsumir: true, actos: [], ...cambios,
  } as unknown as Restitucion
}

/** La pantalla con su lista ya contestada y la persona de la sesión puesta. */
export async function conLista(items: Restitucion[], permisos = TESORERIA) {
  const p = await abrir('/contabilidad/restituciones', permisos)
  TestBed.inject(Sesion).sujeto.set(YO)
  p.http.expectOne((r) => r.url === URL_LISTA).flush({ items })
  await p.asentar()
  return p
}
