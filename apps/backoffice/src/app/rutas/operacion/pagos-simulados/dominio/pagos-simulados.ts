import { HttpClient, httpResource } from '@angular/common/http'
import { inject, Signal } from '@angular/core'
import { catchError, map, of, type Observable } from 'rxjs'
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
  return httpResource<PagosSimuladosDelGrupo>(() => (grupoId() ? urlDeLaSonda(gateway, grupoId()) : undefined))
}

const urlDeLaSonda = (gateway: string, grupoId: string) => `${gateway}/qr/simulador/grupos/${grupoId}/pagos`

/**
 * EJEC-18c · R18-01 · ¿este entorno tiene el simulador? Lo decide el SERVIDOR, no una bandera del front: la fuente de
 * verdad es el perfil Spring `local`/`test` de aportes, el único donde `listarPagosSimuladosDelGrupo` existe (en otro
 * perfil la ruta no se mapea: 404). La sonda es esa consulta existente; solo un 200 dice «sí». 404, 5xx o sin red ⇒
 * «no» (fail-closed): en producción el backoffice no ofrece nada de prueba. El 404 del servidor sigue siendo la barrera.
 * Sin grupo se sondea con el UUID nulo: en TEST responde 200 con la lista vacía; en producción, 404 igual.
 */
export function crearSondaDelSimulador(): (grupoId?: string) => Observable<boolean> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (grupoId) =>
    http.get(urlDeLaSonda(gateway, grupoId || UUID_NULO)).pipe(
      map(() => true),
      catchError(() => of(false)),
    )
}

const UUID_NULO = '00000000-0000-0000-0000-000000000000'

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
