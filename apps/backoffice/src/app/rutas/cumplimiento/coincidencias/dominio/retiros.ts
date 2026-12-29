import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { traducirError } from '../../compartido/errores-de-cumplimiento'

export type RetiroEnviado = {
  ordenId: string
  estado: 'EN_PROCESO' | 'PAGADA' | 'RECHAZADA' | 'REVERSADA'
  neto: { monto: string; moneda: string }
  pedidoEn: string
  /** Vacío: no se sabe cuándo se mandó; no quiere decir que no se mandó. */
  enviadoEn?: string | null
  pagadoEn?: string | null
}
export type Retiros =
  | { tipo: 'cargando' }
  | { tipo: 'lista'; desde: string; items: RetiroEnviado[]; siguiente: string | null }
  | { tipo: 'sinPermiso' }
  | { tipo: 'error' }

/**
 * La hora en que Cumplimiento confirmó la sabe cumplimiento (la de publicidad es la de cuando le llegó el aviso, que es posterior) y los
 * retiros los sabe nucleo-financiero, que deja rastro de cada consulta.
 */
export function consultaDeRetiros() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const id = encodeURIComponent
  const pagina = (socioId: string, desde: string, cursor?: string) =>
    firstValueFrom(
      http.get<{ items: RetiroEnviado[]; proximoCursor?: string | null }>(`${gateway}/billeteras-de-socio/${id(socioId)}/retiros/enviados`, {
        params: { desde, limite: 50, ...(cursor ? { cursor } : {}) },
      }),
    )
  return {
    async desdeLaConfirmacion(socioId: string, cribadoId: string): Promise<Retiros> {
      try {
        const { resueltoEn } = await firstValueFrom(http.get<{ resueltoEn?: string | null }>(`${gateway}/cribados/${id(cribadoId)}`))
        if (!resueltoEn) return { tipo: 'error' }
        const r = await pagina(socioId, resueltoEn)
        return { tipo: 'lista', desde: resueltoEn, items: r.items, siguiente: r.proximoCursor ?? null }
      } catch (x) {
        return traducirError(x).estado === 403 ? { tipo: 'sinPermiso' } : { tipo: 'error' }
      }
    },
    async mas(socioId: string, antes: Extract<Retiros, { tipo: 'lista' }>): Promise<Retiros> {
      try {
        const r = await pagina(socioId, antes.desde, antes.siguiente!)
        return { ...antes, items: [...antes.items, ...r.items], siguiente: r.proximoCursor ?? null }
      } catch {
        return { tipo: 'error' }
      }
    },
  }
}
