import { HttpClient, httpResource } from '@angular/common/http'
import { inject, Signal } from '@angular/core'
import type { Observable } from 'rxjs'
import type { EntradaAvisosSimuladosDelGrupo } from 'clientes/angular/aportes/model/entradaAvisosSimuladosDelGrupo'
import type { PagoSimulado } from 'clientes/angular/aportes/model/pagoSimulado'
import type { PagosSimuladosDelGrupo } from 'clientes/angular/aportes/model/pagosSimuladosDelGrupo'
import type { ResultadoDeAvisoSimulado } from 'clientes/angular/aportes/model/resultadoDeAvisoSimulado'
import type { SalidaAvisosSimuladosDelGrupo } from 'clientes/angular/aportes/model/salidaAvisosSimuladosDelGrupo'
import { GATEWAY } from '../../../../nucleo/gateway'

export type { PagoSimulado, ResultadoDeAvisoSimulado, SalidaAvisosSimuladosDelGrupo }

/**
 * EJEC-18 · «Cargar pagos simulados» (`aportes.yaml`, solo local/test con la pasarela SIMULADA):
 * - `listarPagosSimuladosDelGrupo` `GET /qr/simulador/grupos/{grupoId}/pagos` (ADMIN_PLATAFORMA): los pagos del grupo
 *   cuya orden está en el doble, con el estado de su aviso. Fuera de local/test la ruta no existe: 404.
 * - `emitirAvisosSimuladosDelGrupo` `POST /qr/simulador/grupos/{grupoId}/avisos-de-pago`: cada pago por el camino
 *   CU-100 (aviso firmado → verificación → conciliación) con la clave de idempotencia de SU orden: repetir devuelve
 *   DUPLICADO. El alcance se dice (TODOS o SELECCION), nunca se deduce de una lista vacía.
 */
export function pagosSimuladosDelGrupo(grupoId: Signal<string>) {
  const gateway = inject(GATEWAY)
  return httpResource<PagosSimuladosDelGrupo>(() => (grupoId() ? `${gateway}/qr/simulador/grupos/${grupoId()}/pagos` : undefined))
}

/** El cliente generado tipa `pagoIds` como `Set`, que `JSON.stringify` vuelve `{}`: viaja como arreglo. */
export type PedidoDeAvisos = Omit<EntradaAvisosSimuladosDelGrupo, 'pagoIds'> & { pagoIds?: string[] }

export function crearAvisarPagosSimulados(): (grupoId: string, pedido: PedidoDeAvisos) => Observable<SalidaAvisosSimuladosDelGrupo> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (grupoId, pedido) => http.post<SalidaAvisosSimuladosDelGrupo>(`${gateway}/qr/simulador/grupos/${grupoId}/avisos-de-pago`, pedido)
}

/** Los periodos que aparecen en los pagos, en el orden del servidor (periodo, pago), sin repetir. */
export function periodosDe(pagos: readonly PagoSimulado[]): string[] {
  return [...new Set(pagos.map((p) => p.periodoId))]
}
