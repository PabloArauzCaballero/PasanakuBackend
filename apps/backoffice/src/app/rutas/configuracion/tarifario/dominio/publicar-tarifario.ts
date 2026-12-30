import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { EntradaNuevaVersion } from '../nueva-version/modelo'
import type { PropuestaDeTarifario } from './propuestas-de-tarifario'

/**
 * CU-34 · `proponerTarifario` (`POST /tarifas/tarifarios/propuestas`, TARIFARIO_PROPONER). The idempotency key is tied to
 * the business attempt (the base version): if the response is lost and the person sends again, the server answers with
 * the proposal it already stored (`Idempotency-Key`). Nothing proposed applies until another person publishes it.
 */
export function crearProponerTarifario(): (entrada: EntradaNuevaVersion) => Observable<PropuestaDeTarifario> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (entrada) =>
    http.post<PropuestaDeTarifario>(`${gateway}/tarifas/tarifarios/propuestas`, entrada, {
      context: contextoIdempotente(`nueva-version-de:${entrada.tarifarioBaseId}`),
    })
}
