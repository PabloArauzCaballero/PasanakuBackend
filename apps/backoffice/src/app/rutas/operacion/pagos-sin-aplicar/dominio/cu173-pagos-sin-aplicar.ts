import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { PagoSinAplicar } from 'clientes/angular/aportes/model/pagoSinAplicar'
import type { PagosSinAplicar } from 'clientes/angular/aportes/model/pagosSinAplicar'
import type { ResolucionDePago } from 'clientes/angular/aportes/model/resolucionDePago'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { pedirJson } from '../../dominio/bandeja-por-cursor'

export type { PagoSinAplicar, ResolucionDePago }
export type AccionDeResolucion = ResolucionDePago['accion']

/**
 * CU-173 · la plata que la pasarela confirmó y no se pudo acreditar (`listarPagosSinAplicar`, `GET /pagos/sin-aplicar`,
 * permiso `TESORERIA_OPERAR` o `AUDITORIA_LEER`). El cursor es el identificador de la última fila; hay otra página si esta
 * vino completa. No trae nombre ni cuenta de nadie (respuesta mínima del contrato).
 */
export function pedidorDePagosSinAplicar(): PedirPorCursor<PagoSinAplicar, string> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return async ({ limite, cursor, filtros }) => {
    const p = await pedirJson<PagosSinAplicar>(http, `${gateway}/pagos/sin-aplicar`, { estado: filtros['estado'], limite, despuesDe: cursor })
    return { items: p.items, siguiente: p.items.length === limite ? p.items[p.items.length - 1]!.id : null }
  }
}

export type AccionesDePagoSinAplicar = {
  proponer(pagoId: string, accion: AccionDeResolucion, motivo: string): Observable<ResolucionDePago>
  aprobar(resolucionId: string): Observable<void>
  rechazar(resolucionId: string, motivo: string): Observable<void>
}

/** La clave la gobierna el contenido: reintentar la misma propuesta no crea otra. */
export function accionesDePagoSinAplicar(): AccionesDePagoSinAplicar {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/pagos/sin-aplicar`
  return {
    proponer: (pagoId, accion, motivo) => http.post<ResolucionDePago>(`${base}/${encodeURIComponent(pagoId)}/resoluciones`, { accion, motivo }, { context: contextoIdempotente() }),
    aprobar: (id) => http.post<void>(`${base}/resoluciones/${encodeURIComponent(id)}/aprobacion`, {}),
    rechazar: (id, motivo) => http.post<void>(`${base}/resoluciones/${encodeURIComponent(id)}/rechazo`, { motivo }),
  }
}
