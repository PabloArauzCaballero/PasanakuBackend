import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { pedirJson } from '../../dominio/bandeja-por-cursor'
import type { PagoSinAplicar } from './origen'

/**
 * La lista de los dos servicios (`TESORERIA_OPERAR` o `AUDITORIA_LEER`): el cursor es el identificador de la última fila, y hay
 * otra página si esta vino completa. Proponer, aprobar y rechazar los escribe cada origen con su ruta entera, que es como los
 * controles comparan la pantalla con el contrato.
 */
export function listaDe<T>(url: string, aFila: (item: T) => PagoSinAplicar): PedirPorCursor<PagoSinAplicar, string> {
  const http = inject(HttpClient)
  return async ({ limite, cursor, filtros }) => {
    const p = await pedirJson<{ items: T[] }>(http, url, { estado: filtros['estado'], limite, despuesDe: cursor })
    const items = p.items.map(aFila)
    return { items, siguiente: items.length === limite ? items[items.length - 1]!.id : null }
  }
}
