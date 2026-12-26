import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { pedirJson } from '../../dominio/bandeja-por-cursor'
import type { Origen, PagoSinAplicar } from './origen'

/**
 * Los dos servicios ofrecen lo mismo en su ruta: listar (`TESORERIA_OPERAR` o `AUDITORIA_LEER`), proponer, aprobar y rechazar. El
 * cursor es el identificador de la última fila; hay otra página si esta vino completa.
 */
export function pedidosDe<T>(ruta: string, aFila: (item: T) => PagoSinAplicar): Omit<Origen, 'textos'> {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}${ruta}`
  const pedir: PedirPorCursor<PagoSinAplicar, string> = async ({ limite, cursor, filtros }) => {
    const p = await pedirJson<{ items: T[] }>(http, base, { estado: filtros['estado'], limite, despuesDe: cursor })
    const items = p.items.map(aFila)
    return { items, siguiente: items.length === limite ? items[items.length - 1]!.id : null }
  }
  return {
    pedir,
    // La clave la gobierna el contenido: reintentar la misma propuesta no crea otra.
    proponer: (id, accion, motivo) => http.post(`${base}/${encodeURIComponent(id)}/resoluciones`, { accion, motivo }, { context: contextoIdempotente() }),
    aprobar: (id) => http.post<void>(`${base}/resoluciones/${encodeURIComponent(id)}/aprobacion`, {}),
    rechazar: (id, motivo) => http.post<void>(`${base}/resoluciones/${encodeURIComponent(id)}/rechazo`, { motivo }),
  }
}
