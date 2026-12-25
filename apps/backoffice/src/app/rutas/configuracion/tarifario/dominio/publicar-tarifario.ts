import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { EntradaNuevaVersion, SalidaNuevaVersion } from '../nueva-version/modelo'

/**
 * CU-34 · `publicarTarifario` (`POST /tarifas/tarifarios`, TARIFARIO_PUBLICAR). The idempotency key is tied to the
 * business attempt (the base version): if the response is lost and the person sends again, even after fixing a typo,
 * the server answers with the version it already published instead of cloning another (`Idempotency-Key`, 2.1.0).
 */
export function crearPublicarTarifario(): (entrada: EntradaNuevaVersion) => Observable<SalidaNuevaVersion> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (entrada) =>
    http.post<SalidaNuevaVersion>(`${gateway}/tarifas/tarifarios`, entrada, {
      context: contextoIdempotente(`nueva-version-de:${entrada.tarifarioBaseId}`),
    })
}
