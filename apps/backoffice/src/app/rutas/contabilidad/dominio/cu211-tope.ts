import { HttpClient, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoConClave } from './contrato-erp'

/** Quien da la segunda aprobación de una compra grande y cambia su tope: nunca quien carga, aprueba o paga. */
export const APROBAR_COMPRA_GRANDE = 'CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE'

/** `TopeDeCompra` de `erp.yaml`. */
export type TopeDeCompra = {
  topeId: string
  monto: string
  vigenteDesde: string
  estado: 'PROVISORIO' | 'PENDIENTE' | 'CONFIRMADO' | 'DESCARTADO'
  motivo: string
  propuestoEn: string
  /** Lo propuso esta cuenta: lo puede retirar, no confirmar. */
  propuestoPorLaSesion: boolean
}
/** `vigente` nulo: no hay tope y ninguna compra pide otra aprobación. */
export type TopesDeCompra = { vigente?: string | null; moneda: string; ultimos: TopeDeCompra[] }

/** El día de hoy en Bolivia, `AAAA-MM-DD`: con ese calendario empieza a regir un tope. */
export const hoyEnLaPaz = (): string => new Date().toLocaleDateString('en-CA', { timeZone: 'America/La_Paz' })

export function topesDeCompra() {
  const gateway = inject(GATEWAY)
  return httpResource<TopesDeCompra>(() => `${gateway}/erp/topes-de-compra`)
}

export function crearPropuestaDeTope(): (tope: { monto: string; vigenteDesde: string; motivo: string }) => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (tope) => http.post(`${gateway}/erp/topes-de-compra`, tope, { context: contextoConClave() })
}

export function crearResolucionDeTope(): (topeId: string, resultado: 'CONFIRMADO' | 'DESCARTADO') => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (topeId, resultado) => http.post(`${gateway}/erp/topes-de-compra/${topeId}/resolucion`, { resultado }, { context: contextoConClave() })
}
