import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { CierrePorRevisar } from 'clientes/angular/nucleo-financiero/model/cierrePorRevisar'
import type { PaginaDeCierresPorRevisar } from 'clientes/angular/nucleo-financiero/model/paginaDeCierresPorRevisar'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { pedirJson } from '../../dominio/bandeja-por-cursor'

export type { CierrePorRevisar }

/**
 * CU-215 · grupos que terminaron y no quedaron en cero, o que esperan un asiento (`listarCierresPorRevisar`,
 * `GET /contabilidad/cierres-de-grupos`, TESORERIA_OPERAR). Solo lectura. El cursor es `proximo`, el `cierreId` de la última fila.
 */
export function pedidorDeCierres(): PedirPorCursor<CierrePorRevisar, string> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return async ({ limite, cursor }) => {
    const p = await pedirJson<PaginaDeCierresPorRevisar>(http, `${gateway}/contabilidad/cierres-de-grupos`, { limite, despuesDe: cursor ?? undefined })
    return { items: p.items, siguiente: p.proximo ?? null }
  }
}
