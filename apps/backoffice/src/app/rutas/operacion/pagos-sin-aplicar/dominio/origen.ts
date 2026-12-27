import { InjectionToken } from '@angular/core'
import type { Observable } from 'rxjs'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'

/** Una propuesta sin revisar, venga de una cuota o de una recarga. */
export type Propuesta = { id: string; accion: string; motivo: string; propuestaPor: string }

/** Plata que entró y no llegó a su destino, con lo que la bandeja muestra. */
export type PagoSinAplicar = {
  id: string
  monto?: { monto: string; moneda: string }
  referencia?: string
  motivo: string
  estado: 'PENDIENTE' | 'APLICADO' | 'ANULADO'
  entroEn: string
  acciones: readonly string[]
  propuesta?: Propuesta
}

export type TextosDeOrigen = {
  vacio: string
  explicacionVacio: string
  /** El estado resuelto a favor de la persona, con el nombre que usa cada servicio. */
  aplicado: { valor: string; texto: string }
  anulado: string
  acciones: Readonly<Record<string, string>>
  consecuencias: Readonly<Record<string, string>>
  noSePuede: string
  sinDestino: string
}

/** De dónde sale la lista y a quién se le pide resolver: `aportes` (CU-173) o `nucleo-financiero` (CU-174). */
export type Origen = {
  textos: TextosDeOrigen
  pedir: PedirPorCursor<PagoSinAplicar, string>
  proponer(id: string, accion: string, motivo: string): Observable<unknown>
  aprobar(resolucionId: string): Observable<void>
  rechazar(resolucionId: string, motivo: string): Observable<void>
}

export const ORIGEN = new InjectionToken<Origen>('ORIGEN_DE_PAGOS_SIN_APLICAR')
