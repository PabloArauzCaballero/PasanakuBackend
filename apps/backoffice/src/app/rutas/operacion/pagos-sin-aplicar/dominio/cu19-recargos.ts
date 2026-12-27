import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { RecargoPorDevolver } from 'clientes/angular/aportes/model/recargoPorDevolver'
import type { RecargosPorDevolver } from 'clientes/angular/aportes/model/recargosPorDevolver'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { pedirJson } from '../../dominio/bandeja-por-cursor'

/** Fábrica en contexto de inyección. CU-19: ver los recargos que no correspondían y pedir que se devuelvan. El importe lo pone el servidor. */
export function recargosPorDevolver() {
  const http = inject(HttpClient)
  const ruta = `${inject(GATEWAY)}/pagos/recargos-por-devolver`
  const pedir: PedirPorCursor<RecargoPorDevolver, string> = async ({ limite, cursor }) => {
    const { items } = await pedirJson<RecargosPorDevolver>(http, ruta, { limite, despuesDe: cursor })
    return { items, siguiente: items.length === limite ? items[items.length - 1]!.pagoId : null }
  }
  return {
    pedir,
    pedirDevolucion: (pagoId: string) => firstValueFrom(http.post<unknown>(`${ruta}/${encodeURIComponent(pagoId)}/devolucion`, null, { context: contextoIdempotente() })),
  }
}
