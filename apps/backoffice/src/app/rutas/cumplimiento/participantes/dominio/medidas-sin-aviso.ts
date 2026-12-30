import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { cargadorPorCursor } from '../../../../nucleo/tabla/cursor'
import type { CargadorDePagina } from '../../../../nucleo/tabla/tipos'

/** `MedidaSinAviso` de `identidad.yaml`: no dice de quién es ni la causal. */
export type MedidaSinAviso = {
  expedienteId: string
  cautelar: boolean
  esperaDesde: string
  dias: number
  situacion: 'FALTA_EL_TEXTO' | 'SIN_CONFIRMAR' | 'CORREO_RECHAZADO' | 'RECHAZADO_CON_DECISION'
}

export function cargadorDeMedidasSinAviso(): CargadorDePagina<MedidaSinAviso> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/identidad/medidas-cuenta/sin-aviso`
  return cargadorPorCursor<MedidaSinAviso, string>(async ({ limite, cursor }) => {
    const params: Record<string, string | number> = cursor ? { limite, despuesDe: cursor } : { limite }
    const r = await firstValueFrom(http.get<{ medidas: MedidaSinAviso[]; siguiente?: string }>(url, { params }))
    return { items: r.medidas, siguiente: r.siguiente ?? null }
  })
}

/** De quién es se sabe abriendo el expediente, con su rastro: recién cuando alguien lo pide. */
export function crearDuenoDeLaMedida(): (expedienteId: string) => Promise<string> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return async (id) => (await firstValueFrom(http.get<{ usuarioId: string }>(`${gateway}/identidad/medidas-cuenta/${encodeURIComponent(id)}`))).usuarioId
}
