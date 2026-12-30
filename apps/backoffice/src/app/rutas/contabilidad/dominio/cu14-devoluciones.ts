import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { PaginaDeReembolsos } from 'clientes/angular/aportes/model/paginaDeReembolsos'
import type { ReembolsoEnLista } from 'clientes/angular/aportes/model/reembolsoEnLista'
import type { PaginaDeSolicitudesDeReverso } from 'clientes/angular/nucleo-financiero/model/paginaDeSolicitudesDeReverso'
import type { SolicitudDeReverso } from 'clientes/angular/nucleo-financiero/model/solicitudDeReverso'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import type { PedirPorCursor } from '../../../nucleo/tabla/cursor'
import { textosPorAutorizar } from '../../operacion/por-autorizar/textos'
import { textosDevoluciones as T } from '../devoluciones/textos'

/** Reversos (CU-14, en nucleo-financiero) y reembolsos (CU-19, en aportes): cada uno vive en su servicio y se ve aunque el otro no conteste. */
export type ClaseDeDevolucion = 'reversos' | 'reembolsos'
export type EstadoDeDevolucion = keyof typeof T.estados
type Enlace = { readonly clase: 'MOVIMIENTO' | 'APORTE' | 'REEMBOLSO'; readonly id: string; readonly texto: string }

export type Devolucion = {
  readonly id: string
  readonly estado: EstadoDeDevolucion
  readonly pedidaEn: string
  readonly resueltaEn?: string
  readonly monto: string
  readonly moneda: string
  readonly motivo: string
  readonly detalle?: string
  readonly motivoRechazo?: string
  readonly pidio?: string
  readonly resolvio?: string
  /** A dónde ir en el libro: lo que se devolvió, la cuota y el asiento de la devolución. */
  readonly enlaces: readonly Enlace[]
  readonly avisos: readonly string[]
}

type Cursor = { a: string; b: string }

const motivoDe = (codigo: string) => textosPorAutorizar.motivos[codigo] ?? codigo

export function deReverso(r: SolicitudDeReverso): Devolucion {
  const enlaces: Enlace[] = [
    r.obligacionId ? { clase: 'APORTE', id: r.obligacionId, texto: T.enlaces.cuota } : { clase: 'MOVIMIENTO', id: r.transaccionOriginalId, texto: T.enlaces.original },
    ...(r.transaccionReversoId ? [{ clase: 'MOVIMIENTO', id: r.transaccionReversoId, texto: T.enlaces.reverso } as const] : []),
  ]
  return {
    id: r.id, estado: r.estado as EstadoDeDevolucion, pedidaEn: r.solicitadaEn, resueltaEn: r.resueltaEn, monto: r.importe.monto, moneda: r.importe.moneda,
    motivo: motivoDe(r.tipo), detalle: r.motivo, motivoRechazo: r.motivoRechazo, pidio: r.solicitadaPor, resolvio: r.resueltaPor, enlaces,
    avisos: [...(r.restitucionPendiente ? [T.avisos.restitucion] : []), ...(r.impedimento ? [textosPorAutorizar.impedimentos[r.impedimento]] : [])],
  }
}

export function deReembolso(r: ReembolsoEnLista): Devolucion {
  const hecho = r.estado === 'EJECUTADO'
  return {
    id: r.reembolsoId, estado: r.estado as EstadoDeDevolucion, pedidaEn: r.solicitadoEn, resueltaEn: r.resueltoEn, monto: r.monto, moneda: r.moneda,
    motivo: motivoDe(r.motivo), motivoRechazo: r.motivoRechazo, pidio: r.solicitadoPor, resolvio: r.resueltoPor,
    enlaces: [{ clase: 'APORTE', id: r.obligacionId, texto: T.enlaces.cuota }, ...(hecho && r.porLaBilletera ? [{ clase: 'REEMBOLSO', id: r.reembolsoId, texto: T.enlaces.reembolso } as const] : [])],
    avisos: hecho && !r.porLaBilletera ? [T.avisos.fueraDeLaBilletera] : [],
  }
}

const RUTAS: Record<ClaseDeDevolucion, string> = { reversos: '/billetera/reversos', reembolsos: '/pagos/reembolsos' }

/** Una fábrica en contexto de inyección: ninguna pantalla importa `HttpClient`. */
export function devolucionesDe() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    listar: (clase: ClaseDeDevolucion): PedirPorCursor<Devolucion, Cursor> => async ({ limite, cursor, filtros }) => {
      const params = { ...filtros, limite: String(limite), ...(cursor ? { antesDe: cursor.a, antesDeId: cursor.b } : {}) }
      const p = await firstValueFrom(http.get<PaginaDeSolicitudesDeReverso | PaginaDeReembolsos>(`${gateway}${RUTAS[clase]}`, { params }))
      const items = clase === 'reversos' ? (p as PaginaDeSolicitudesDeReverso).items.map(deReverso) : (p as PaginaDeReembolsos).items.map(deReembolso)
      return { items, siguiente: p.proximoAntesDe && p.proximoAntesDeId ? { a: p.proximoAntesDe, b: p.proximoAntesDeId } : null }
    },
    /** Primer acto de CU-14: queda pedido y no mueve plata. El reintento sin respuesta lleva la misma clave. */
    pedirReverso: (transaccionOriginalId: string, tipo: string, motivo: string) =>
      firstValueFrom(http.post<unknown>(`${gateway}/billetera/reversos`, { transaccionOriginalId, tipo, motivo }, { context: contextoIdempotente() })),
  }
}

/** El segundo acto de CU-14 cuando es lo propio: quien pidió el reverso lo retira con su motivo. Aparte para que solo lo «pida» quien lo ofrece. */
export function retiroDeReverso() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (solicitudId: string, motivo: string) => firstValueFrom(http.post<unknown>(`${gateway}/billetera/reversos/${solicitudId}/rechazo`, { motivo }))
}
