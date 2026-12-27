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
  /** `PROGRAMADO`: confirmado y todavía no empezó. `CANCELADO`: lo estaba, y otro confirmado después lo reemplazó. */
  estado: 'PROVISORIO' | 'PENDIENTE' | 'PROGRAMADO' | 'CONFIRMADO' | 'CANCELADO' | 'DESCARTADO'
  motivo: string
  propuestoEn: string
  /** Lo propuso esta cuenta: lo puede retirar, no confirmar. */
  propuestoPorLaSesion: boolean
  /** El programado que cancela, o canceló, al confirmarse. */
  cancelaTopeId?: string | null
}
/** `vigente` nulo: no hay tope y ninguna compra pide otra aprobación. */
export type TopesDeCompra = { vigente?: string | null; moneda: string; ultimos: TopeDeCompra[] }

export function topesDeCompra() {
  const gateway = inject(GATEWAY)
  return httpResource<TopesDeCompra>(() => `${gateway}/erp/topes-de-compra`)
}

export function crearPropuestaDeTope(): (tope: { monto: string; vigenteDesde: string; motivo: string; cancelaTopeId?: string }) => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (tope) => http.post(`${gateway}/erp/topes-de-compra`, tope, { context: contextoConClave() })
}

export function crearResolucionDeTope(): (topeId: string, resultado: 'CONFIRMADO' | 'DESCARTADO') => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (topeId, resultado) => http.post(`${gateway}/erp/topes-de-compra/${topeId}/resolucion`, { resultado }, { context: contextoConClave() })
}
