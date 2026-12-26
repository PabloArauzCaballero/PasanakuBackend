import { HttpClient } from '@angular/common/http'
import { inject, resource, type Signal } from '@angular/core'
import type { EntradaRevisionDeConocimiento, RevisionDeConocimiento, SalidaRevisionDeConocimiento } from 'clientes/angular/cumplimiento'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import type { Recibo } from './cu43-reportes'
import type { Errores } from './validacion'

export type { EntradaRevisionDeConocimiento, SalidaRevisionDeConocimiento }

/** CU-06 · lo que hace falta para revisar a alguien (`consultarRevisionDeConocimiento`). Cada consulta queda registrada: se pide al abrir. */
export function revisionPorHacer(calificacionId: Signal<string | null>) {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return resource({
    params: () => calificacionId() ?? undefined,
    loader: ({ params }) => firstValueFrom(http.get<RevisionDeConocimiento>(`${gateway}/uif/revisiones-de-conocimiento/${params}`)),
  })
}

/** CU-06 · dejar constancia de que se hizo (`registrarRevisionDeConocimiento`, R-UIF-25). */
export function registrarRevision() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return async (calificacionId: string, entrada: EntradaRevisionDeConocimiento): Promise<Recibo<SalidaRevisionDeConocimiento>> => {
    const r = await firstValueFrom(http.post<SalidaRevisionDeConocimiento>(`${gateway}/uif/revisiones-de-conocimiento/${calificacionId}`, entrada, { context: contextoIdempotente(), observe: 'response' }))
    return { salida: r.body as SalidaRevisionDeConocimiento, yaExistia: r.status === 200 }
  }
}

export type DatosDeRevision = { resultado: string | null; fundamento: string; respaldo: string }
export type CampoDeRevision = keyof DatosDeRevision

export function validarRevision(d: DatosDeRevision): Errores<CampoDeRevision> {
  const e: Errores<CampoDeRevision> = {}
  if (!d.resultado) e.resultado = 'Elegí cómo terminó la revisión.'
  const fundamento = d.fundamento.trim().length
  if (fundamento < 30 || fundamento > 1000) e.fundamento = 'Contá qué miraste, entre 30 y 1.000 caracteres.'
  const respaldo = d.respaldo.trim().length
  if (respaldo < 3 || respaldo > 255) e.respaldo = 'Indicá dónde queda la documentación, entre 3 y 255 caracteres.'
  return e
}
