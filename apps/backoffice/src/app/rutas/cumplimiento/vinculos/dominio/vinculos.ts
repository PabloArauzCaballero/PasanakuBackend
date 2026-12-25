import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { PaginaDePosiblesVinculos, PosibleVinculo } from 'clientes/angular/publicidad'
import type { Tono } from '@aportaya/ui/tono/tono'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import { cargadorPorCursor } from '../../../../nucleo/tabla/cursor'
import type { CargadorDePagina } from '../../../../nucleo/tabla/tipos'
import { textosVinculos } from '../textos'

/** CU-143 · quién del equipo podría ser dueño de un negocio: la bandeja y su resolución (publicidad 5.0.0). */
export type { PosibleVinculo }
export type EstadoDeVinculo = `${PosibleVinculo['estado']}`
export type DecisionDeVinculo = Exclude<EstadoDeVinculo, 'ABIERTO'>
export const TONO_DE_VINCULO: Record<EstadoDeVinculo, Tono> = { ABIERTO: 'aviso', MISMA_PERSONA: 'error', OTRA_PERSONA: 'ok' }
export const LARGO_DEL_MOTIVO = { min: 10, max: 500 } as const

export function problemasDeVinculo(decision: DecisionDeVinculo | null, motivo: string): ('decision' | 'motivo')[] {
  const n = motivo.trim().length
  return [...(decision ? [] : ['decision' as const]), ...(n < LARGO_DEL_MOTIVO.min || n > LARGO_DEL_MOTIVO.max ? ['motivo' as const] : [])]
}

export function cargadorDeVinculos(): CargadorDePagina<PosibleVinculo> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/socios/posibles-vinculos`
  return cargadorPorCursor<PosibleVinculo, string>(async ({ limite, cursor }) => {
    const r = await firstValueFrom(http.get<PaginaDePosiblesVinculos>(url, { params: { limite, ...(cursor ? { cursor } : {}) } }))
    return { items: [...r.items], siguiente: r.proximoCursor ?? null }
  })
}

export function resolverVinculo() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (vinculoId: string, decision: DecisionDeVinculo, motivo: string): Promise<PosibleVinculo> =>
    firstValueFrom(http.post<PosibleVinculo>(`${gateway}/socios/posibles-vinculos/${encodeURIComponent(vinculoId)}/resolucion`, { decision, motivo: motivo.trim() }, { context: contextoIdempotente() }))
}

const E = textosVinculos.errores
export function rechazoDeVinculo(e: ErrorTraducido): string {
  if (e.codigo === 'AP-CU143-15') return E.noPodes
  if (e.codigo === 'AP-CU143-17' || e.estado === 404) return E.yaResuelto
  if (e.estado === 503) return E.noSePudo
  if (e.estado === 403) return E.sinPermiso
  return e.sinConexion || e.tiempoAgotado ? E.sinConfirmar : e.mensaje
}
