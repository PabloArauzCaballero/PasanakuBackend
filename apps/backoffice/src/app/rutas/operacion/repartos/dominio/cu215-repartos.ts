import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { PaginaDeRepartos } from 'clientes/angular/nucleo-financiero/model/paginaDeRepartos'
import type { Reparto } from 'clientes/angular/nucleo-financiero/model/reparto'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { pedirJson } from '../../dominio/bandeja-por-cursor'

export type { Reparto }

/**
 * CU-215 · pagos pendientes de grupos que terminaron (`listarRepartosPorRevisar`, `GET /contabilidad/repartos`,
 * TESORERIA_OPERAR). Solo lectura, el más viejo primero. El cursor es `proximo`, el `repartoId` de la última fila.
 */
export function pedirRepartos(http: HttpClient, gateway: string): PedirPorCursor<Reparto, string> {
  return async ({ limite, cursor }) => {
    const p = await pedirJson<PaginaDeRepartos>(http, `${gateway}/contabilidad/repartos`, { limite, despuesDe: cursor ?? undefined })
    return { items: p.items, siguiente: p.proximo ?? null }
  }
}

/** Fábrica en contexto de inyección: la pantalla no importa `HttpClient`. */
export function pedidorDeRepartos(): PedirPorCursor<Reparto, string> {
  return pedirRepartos(inject(HttpClient), inject(GATEWAY))
}
