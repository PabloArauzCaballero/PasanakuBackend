import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { OrdenPorSimular } from 'clientes/angular/nucleo-financiero/model/ordenPorSimular'
import type { OrdenSimulada } from 'clientes/angular/nucleo-financiero/model/ordenSimulada'
import type { PaginaDeOrdenesPorSimular } from 'clientes/angular/nucleo-financiero/model/paginaDeOrdenesPorSimular'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { cursorDe, pedirJson } from '../../dominio/bandeja-por-cursor'

/**
 * CU-10 y CU-11 · recargas y retiros que un operador puede terminar en un ambiente de PRUEBA (`nucleo-financiero`):
 * - `GET /pagos-de-prueba/operacion/recargas` y `POST …/recargas/{ordenId}/pago` o `/rechazo` (RECARGA_ACREDITAR)
 * - `GET /pagos-de-prueba/operacion/retiros` y `POST …/retiros/{ordenId}/desembolso` (ENTREGA_EJECUTAR)
 * Fuera de local/test ninguna existe (404). Ninguna es otro camino para mover saldo: solo cambia lo que contesta el
 * proveedor de prueba. Nadie termina una propia.
 */
export type ClaseDeOrden = 'recargas' | 'retiros'
export type FinalDeOrden = `${OrdenSimulada['estado']}`
type Cursor = { a: string; b: string }

const urlDeOrdenes = (gateway: string, clase: ClaseDeOrden) =>
  clase === 'recargas' ? `${gateway}/pagos-de-prueba/operacion/recargas` : `${gateway}/pagos-de-prueba/operacion/retiros`

export function pedidorDeOrdenes(clase: ClaseDeOrden): PedirPorCursor<OrdenPorSimular, Cursor> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return async ({ limite, cursor }) => {
    const p = await pedirJson<PaginaDeOrdenesPorSimular>(http, urlDeOrdenes(gateway, clase), { limite, despuesDeFecha: cursor?.a, despuesDeId: cursor?.b })
    return { items: p.items, siguiente: cursorDe(p.items, p.proximoFecha, p.proximoId) }
  }
}

/** Termina la orden. La clave la gobierna el contenido: si la respuesta se pierde, repetir no la termina dos veces. */
export function crearTerminarOrden(): (clase: ClaseDeOrden, ordenId: string, final: FinalDeOrden) => Promise<OrdenSimulada> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (clase, ordenId, final) => {
    const id = encodeURIComponent(ordenId)
    const context = contextoIdempotente()
    return firstValueFrom(
      clase === 'recargas'
        ? final === 'RECHAZADA'
          ? http.post<OrdenSimulada>(`${gateway}/pagos-de-prueba/operacion/recargas/${id}/rechazo`, null, { context })
          : http.post<OrdenSimulada>(`${gateway}/pagos-de-prueba/operacion/recargas/${id}/pago`, null, { context })
        : http.post<OrdenSimulada>(`${gateway}/pagos-de-prueba/operacion/retiros/${id}/desembolso`, { resultado: final === 'PAGADA' ? 'PAGADO' : 'RECHAZADO' }, { context }),
    )
  }
}
