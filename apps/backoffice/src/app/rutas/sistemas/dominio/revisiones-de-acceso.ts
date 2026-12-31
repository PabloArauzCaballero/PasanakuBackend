import { HttpClient, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

/** CU-08 · constancias de revisión de accesos. Los números los cuenta el servidor. */
export type RevisionDeAcceso = {
  id: string
  revisadaPorNombre?: string | null
  revisadaEn: string
  asignacionesVivas: number
  asignacionesSinUso: number
  diasSinUso: number
  observacion?: string | null
}

export function revisionesDeAcceso() {
  const gateway = inject(GATEWAY)
  return httpResource<{ items: RevisionDeAcceso[] }>(() => `${gateway}/usuarios-internos/accesos/revisiones`)
}

export function registroDeRevision() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (observacion: string, intento: string) =>
    firstValueFrom(http.post<RevisionDeAcceso>(`${gateway}/usuarios-internos/accesos/revisiones`, observacion ? { observacion } : {}, { context: contextoIdempotente(intento) }))
}
