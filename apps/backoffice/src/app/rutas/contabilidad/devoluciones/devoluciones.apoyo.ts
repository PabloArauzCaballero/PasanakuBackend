import type { ReembolsoEnLista } from 'clientes/angular/aportes/model/reembolsoEnLista'
import type { SolicitudDeReverso } from 'clientes/angular/nucleo-financiero/model/solicitudDeReverso'
import { id } from '../listado/libro.apoyo'

/** Filas sintéticas con la forma de los dos contratos. */
export function reverso(n: number, cambios: Partial<Record<keyof SolicitudDeReverso, unknown>> = {}): SolicitudDeReverso {
  return {
    id: id(n), transaccionOriginalId: id(100 + n), tipoDeTransaccion: 'RECARGA', tipo: 'ERROR_OPERATIVO', motivo: `Se cobró dos veces la orden ${n}`,
    importe: { monto: '35.00', moneda: 'BOB' }, estado: 'SOLICITADA', solicitadaPor: id(700), solicitadaEn: '2026-12-10T12:00:00Z', restitucionPendiente: false, ...cambios,
  } as unknown as SolicitudDeReverso
}

export function reembolso(n: number, cambios: Partial<Record<keyof ReembolsoEnLista, unknown>> = {}): ReembolsoEnLista {
  return {
    reembolsoId: id(n), pagoId: id(200 + n), obligacionId: id(300 + n), motivo: 'DUPLICADO', monto: '80.00', moneda: 'BOB', estado: 'EJECUTADO',
    solicitadoPor: id(701), solicitadoEn: '2026-12-09T12:00:00Z', resueltoPor: id(702), resueltoEn: '2026-12-10T12:00:00Z', porLaBilletera: true, ...cambios,
  } as unknown as ReembolsoEnLista
}
