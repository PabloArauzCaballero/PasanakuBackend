import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import type { LevantarRestriccion200Response, PaginaDeRestriccionesDeCobranza, RestriccionDeCobranza } from 'clientes/angular/garantia'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { CargadorDePagina } from '../../../../nucleo/tabla/tipos'

export type { RestriccionDeCobranza }

/** CU-27 · las restricciones de cobranza vigentes, paginadas en el servidor. */
export function cargadorDeRestricciones(): CargadorDePagina<RestriccionDeCobranza> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/cobranza/restricciones`
  return async ({ pagina, tamano }) => {
    const r = await firstValueFrom(http.get<PaginaDeRestriccionesDeCobranza>(url, { params: { pagina, limite: tamano } }))
    return { filas: [...r.items], total: r.total }
  }
}

/** `levantada: false` quiere decir que ya no estaba para levantar: el servidor no lo trata como error. */
export function crearLevantarRestriccion(): (restriccionId: string, motivo: string) => Observable<LevantarRestriccion200Response> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (id, motivo) => http.post<LevantarRestriccion200Response>(`${gateway}/cobranza/restricciones/${encodeURIComponent(id)}/levantamiento`, { motivo })
}
