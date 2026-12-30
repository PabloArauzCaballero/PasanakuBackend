import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { RepartoDeRecargos } from 'clientes/angular/garantia/model/repartoDeRecargos'
import { GATEWAY } from '../../../../nucleo/gateway'

export type { RepartoDeRecargos }

/** CU-29 · los recargos que sobran al cerrar un grupo: una persona prepara y **otra** autoriza (lo exige el servidor). */
export function repartoDeRecargosDe() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/garantia/fondos`
  return {
    preparar: (grupoId: string) => firstValueFrom(http.post<RepartoDeRecargos>(`${base}/${grupoId}/reparto-de-recargos`, null)),
    autorizar: (grupoId: string) => firstValueFrom(http.post<RepartoDeRecargos>(`${base}/${grupoId}/reparto-de-recargos/autorizacion`, null)),
  }
}
