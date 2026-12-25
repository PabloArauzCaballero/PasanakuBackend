import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { cursorDe, pedirJson } from '../../dominio/bandeja-por-cursor'

/**
 * CU-10 y CU-11 · recargas y retiros que un operador puede terminar en un ambiente de PRUEBA (`nucleo-financiero`):
 * - `GET /pagos-de-prueba/operacion/recargas` y `POST …/recargas/{ordenId}/pago` (RECARGA_ACREDITAR)
 * - `GET /pagos-de-prueba/operacion/retiros` y `POST …/retiros/{ordenId}/desembolso` (ENTREGA_EJECUTAR)
 * Fuera de local/test ninguna existe (404). Ninguna es otro camino para mover saldo: solo cambia lo que contesta el
 * proveedor de prueba. Tipos escritos acá hasta que el contrato esté en `dev`; después salen del cliente generado.
 */
export type ClaseDeOrden = 'recargas' | 'retiros'
export type OrdenPorSimular = { ordenId: string; monto: { monto: string; moneda: string }; solicitadaEn?: string; solicitadoEn?: string }
export type FinalDeOrden = 'ACREDITADA' | 'PAGADA' | 'RECHAZADA'
export type OrdenSimulada = { ordenId: string; estado: FinalDeOrden }
type Pagina = { items: OrdenPorSimular[]; proximoFecha?: string | null; proximoId?: string | null }
type Cursor = { a: string; b: string }

export const urlDeOrdenes = (gateway: string, clase: ClaseDeOrden) => `${gateway}/pagos-de-prueba/operacion/${clase}`

export function pedidorDeOrdenes(clase: ClaseDeOrden): PedirPorCursor<OrdenPorSimular, Cursor> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return async ({ limite, cursor }) => {
    const p = await pedirJson<Pagina>(http, urlDeOrdenes(gateway, clase), { limite, despuesDeFecha: cursor?.a, despuesDeId: cursor?.b })
    return { items: p.items, siguiente: cursorDe(p.items, p.proximoFecha, p.proximoId) }
  }
}

/** Termina la orden. La clave la gobierna el contenido: si la respuesta se pierde, repetir no la termina dos veces. */
export function crearTerminarOrden(): (clase: ClaseDeOrden, ordenId: string, final: FinalDeOrden) => Promise<OrdenSimulada> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (clase, ordenId, final) => {
    const orden = `${urlDeOrdenes(gateway, clase)}/${encodeURIComponent(ordenId)}`
    const [url, cuerpo] = clase === 'recargas' ? [`${orden}/pago`, null] : [`${orden}/desembolso`, { resultado: final === 'PAGADA' ? 'PAGADO' : 'RECHAZADO' }]
    return firstValueFrom(http.post<OrdenSimulada>(url, cuerpo, { context: contextoIdempotente() }))
  }
}
