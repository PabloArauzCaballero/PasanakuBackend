import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { ItemRecarga } from 'clientes/angular/nucleo-financiero/model/itemRecarga'
import type { PaginaRecargas } from 'clientes/angular/nucleo-financiero/model/paginaRecargas'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { cursorDe, pedirJson } from '../../dominio/bandeja-por-cursor'

export type { ItemRecarga }

/**
 * CU-10 · bandeja de recargas para operación (`listarRecargas`, `GET /billetera/recargas`, permiso `RECARGA_VER`).
 * Cursor `(despuesDeFecha, despuesDeId)` descendente, de la más nueva a la más antigua. La fila trae identificadores,
 * estado e importes con su moneda; no trae nombre de la persona (respuesta mínima del contrato).
 */
type Cursor = { a: string; b: string }

export function pedirRecargas(http: HttpClient, gateway: string): PedirPorCursor<ItemRecarga, Cursor> {
  return async ({ limite, cursor }) => {
    const p = await pedirJson<PaginaRecargas>(http, `${gateway}/billetera/recargas`, {
      limite,
      despuesDeFecha: cursor?.a,
      despuesDeId: cursor?.b,
    })
    return { items: p.items, siguiente: cursorDe(p.items, p.proximoFecha, p.proximoId) }
  }
}

/** Fábrica en contexto de inyección: la pantalla no importa `HttpClient` (checker «sin red en vista»). */
export function pedidorDeRecargas(): PedirPorCursor<ItemRecarga, Cursor> {
  return pedirRecargas(inject(HttpClient), inject(GATEWAY))
}
