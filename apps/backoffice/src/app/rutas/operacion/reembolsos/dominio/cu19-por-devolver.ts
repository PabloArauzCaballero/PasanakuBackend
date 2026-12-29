import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { PaginaDeReembolsosPorDevolver } from 'clientes/angular/aportes/model/paginaDeReembolsosPorDevolver'
import type { ReembolsoPorDevolver } from 'clientes/angular/aportes/model/reembolsoPorDevolver'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { cursorDe, pedirJson } from '../../dominio/bandeja-por-cursor'

export type { ReembolsoPorDevolver }

/**
 * CU-19 · reembolsos aprobados cuya plata todavía no llegó (`listarReembolsosPorDevolver`, `GET
 * /pagos/reembolsos/por-devolver`, `TESORERIA_OPERAR` o `AUDITORIA_LEER`). Cursor `(despuesDe, despuesDeId)`, del más viejo al más nuevo.
 */
type Cursor = { a: string; b: string }

export function pedidorDeReembolsosPorDevolver(): PedirPorCursor<ReembolsoPorDevolver, Cursor> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/pagos/reembolsos/por-devolver`
  return async ({ limite, cursor }) => {
    const p = await pedirJson<PaginaDeReembolsosPorDevolver>(http, url, { limite, despuesDe: cursor?.a, despuesDeId: cursor?.b })
    return { items: p.items, siguiente: cursorDe(p.items, p.proximoDespuesDe, p.proximoDespuesDeId) }
  }
}

/** Días enteros desde que se aprobó: lo que ordena la urgencia. */
export function diasEsperando(aprobadoEn: string, ahora: number = Date.now()): number {
  return Math.max(0, Math.floor((ahora - Date.parse(aprobadoEn)) / 86_400_000))
}
