import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { EntradaFondeoDelPozo } from 'clientes/angular/entregas/model/entradaFondeoDelPozo'
import type { EntradaOrdenDesembolso } from 'clientes/angular/entregas/model/entradaOrdenDesembolso'
import type { SalidaAutorizacion } from 'clientes/angular/entregas/model/salidaAutorizacion'
import type { SalidaFondeoDelPozo } from 'clientes/angular/entregas/model/salidaFondeoDelPozo'
import type { SalidaOrdenDesembolso } from 'clientes/angular/entregas/model/salidaOrdenDesembolso'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'

export type { EntradaFondeoDelPozo, EntradaOrdenDesembolso, SalidaAutorizacion, SalidaFondeoDelPozo, SalidaOrdenDesembolso }

/**
 * CU-22 / CU-28 · la mesa de entrega, sobre `entregas.yaml` 2.2.0. Solo las tres operaciones VIGENTES:
 *
 * - `fondearPozo` (`POST /entregas/pozo-completo`, ENTREGA_EJECUTAR, Idempotency-Key): el pedido trae solo
 *   identificadores; el pozo y lo confirmado los afirma `aportes`, nunca el cliente.
 * - `autorizarEntrega` (`POST /entregas/{id}/autorizacion`, ENTREGA_AUTORIZAR, sin cuerpo ni clave): el servidor la
 *   hace idempotente por estado (la segunda vez responde 422 AP-CU22-03).
 * - `emitirOrdenDesembolso` (`POST /desembolsos`, ENTREGA_EJECUTAR, Idempotency-Key): una orden viva por entrega.
 *
 * `liquidarEntrega`, `ejecutarEntrega` y `anotarRespuestaDesembolso` responden 410 (retiradas): no se llaman. La entrega
 * queda ENTREGADA cuando el proveedor acredita el desembolso con su aviso firmado; ninguna persona la cierra a mano.
 * El contrato no publica una lectura de entregas: la mesa trabaja con el identificador y con lo que devuelve el fondeo.
 */
export const METODOS_DE_DESEMBOLSO = ['TRANSFERENCIA_BANCARIA', 'BILLETERA_MOVIL', 'QR_ENVIO', 'COMPENSACION_INTERNA'] as const

/** `glosa` del contrato: `maxLength: 140`. */
export const GLOSA_MAXIMA = 140

/** Identificadores del contrato (`format: uuid`). */
export const ES_UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

/** `fechaProgramada` (`format: date`): AAAA-MM-DD de calendario real. */
export function esFechaDeCalendario(texto: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(texto)) return false
  const [a, m, d] = texto.split('-').map(Number) as [number, number, number]
  const f = new Date(Date.UTC(a, m - 1, d))
  return f.getUTCFullYear() === a && f.getUTCMonth() === m - 1 && f.getUTCDate() === d
}

export type MesaDeEntrega = {
  fondear: (entrada: EntradaFondeoDelPozo) => Observable<SalidaFondeoDelPozo>
  autorizar: (entregaId: string) => Observable<SalidaAutorizacion>
  emitir: (entrada: EntradaOrdenDesembolso) => Observable<SalidaOrdenDesembolso>
}

/**
 * Las tres llamadas. La clave de idempotencia la gobierna el CONTENIDO (`contextoIdempotente`): reintentar el mismo
 * fondeo u orden tras perder la respuesta sale con la MISMA clave y el servidor devuelve lo ya registrado (200,
 * `esNuevo/esNueva=false`). Autorizar no lleva clave: el contrato no la declara.
 */
export function crearMesaDeEntrega(): MesaDeEntrega {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    fondear: (entrada) => http.post<SalidaFondeoDelPozo>(`${gateway}/entregas/pozo-completo`, entrada, { context: contextoIdempotente() }),
    autorizar: (entregaId) => http.post<SalidaAutorizacion>(`${gateway}/entregas/${entregaId}/autorizacion`, null),
    emitir: (entrada) => http.post<SalidaOrdenDesembolso>(`${gateway}/desembolsos`, entrada, { context: contextoIdempotente() }),
  }
}
