import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { TipoDeCambio } from '../nueva-version/modelo'

/** `PropuestaDeTarifario` (`tarifas.yaml` 7.0.0): lo propuesto no rige hasta que otra persona lo publica. */
export type PropuestaDeTarifario = {
  id: string
  codigo?: string
  nombre: string
  tipoCambio: TipoDeCambio
  diasPreaviso: number
  actaComite: string
  deltaIngresoEstimado: string
  moneda: 'BOB' | 'USD'
  usuariosImpactados: number
  estado: 'PROPUESTA' | 'PUBLICADA' | 'DEVUELTA'
  propuestaPor: string
  propuestaEn: string
}

export type PaginaDePropuestas = { items: PropuestaDeTarifario[]; proximoAntesDe?: string | null; proximoAntesDeId?: string | null }

/** CU-34 · listar, publicar y devolver propuestas. Publicar es idempotente para la misma persona; lo decide el servidor. */
export function crearPropuestasDeTarifario() {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/tarifas/tarifarios/propuestas`
  return {
    pendientes: (cursor?: { antesDe: string; antesDeId: string }): Observable<PaginaDePropuestas> =>
      http.get<PaginaDePropuestas>(url, { params: { estado: 'PROPUESTA', limite: 20, ...cursor } }),
    publicar: (id: string): Observable<unknown> => http.post(`${url}/${id}/publicacion`, null),
    devolver: (id: string, motivo: string): Observable<unknown> => http.post(`${url}/${id}/devolucion`, { motivo }),
  }
}
