import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { EntradaAvanzarEtapaDeIncidente, EntradaDeclararIncidente, IncidenteOperativo } from 'clientes/angular/auditoria'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

/** CU-159 · the stages in order and what each one is called on screen. */
export const ETAPAS = ['DETECTADO', 'MITIGADO', 'POST_MORTEM', 'RESUELTO'] as const
export type Etapa = (typeof ETAPAS)[number]
export const NOMBRE_DE_ETAPA: Readonly<Record<Etapa, string>> = { DETECTADO: 'Detectado', MITIGADO: 'Mitigado', POST_MORTEM: 'Post mortem', RESUELTO: 'Resuelto' }

/** The next stage, or null when the incident is resolved (or the stage is unknown to this screen). */
export function etapaSiguiente(etapa: string | undefined): Etapa | null {
  const i = ETAPAS.indexOf(etapa as Etapa)
  return i < 0 || i === ETAPAS.length - 1 ? null : (ETAPAS[i + 1] ?? null)
}

/** A refusal ready for the form: tied to its field when the server says which one, general otherwise. */
export type RechazoDeIncidente = { campo?: 'causaRaiz'; mensaje: string; trazaId?: string; estado?: number }

const POR_CODIGO: Readonly<Record<string, RechazoDeIncidente>> = {
  'AP-CU159-01': { mensaje: 'Solo se puede pasar a la etapa siguiente. Actualizá la lista y volvé a intentar.' },
  'AP-CU159-02': { campo: 'causaRaiz', mensaje: 'Para pasar a post mortem escribí la causa raíz (al menos 10 caracteres).' },
  'AP-CU159-03': { mensaje: 'Otra persona movió este incidente mientras tanto. Actualizá la lista para ver su etapa actual; lo que escribiste sigue acá.' },
  'AP-CU159-04': { mensaje: 'Ese incidente ya no existe. Actualizá la lista.' },
}

/**
 * Translates what the network chain threw (already an `ErrorTraducido`, never the raw backend message) into a form
 * refusal. The CU-159 codes are mapped here and not in the shared catalog, which belongs to every screen.
 */
export function rechazoDe(e: unknown): RechazoDeIncidente {
  const t = (e ?? {}) as Partial<ErrorTraducido>
  const conocido = t.codigo ? POR_CODIGO[t.codigo] : undefined
  if (conocido) return { ...conocido, trazaId: t.trazaId, estado: t.estado }
  if (t.estado === 400) return { mensaje: 'Revisá los campos: alguno quedó fuera de su largo permitido.', trazaId: t.trazaId, estado: 400 }
  return { mensaje: typeof t.mensaje === 'string' ? t.mensaje : 'No se pudo guardar. Probá de nuevo.', trazaId: t.trazaId, estado: t.estado }
}

/**
 * CU-159 · `POST /plataforma/incidentes` and `POST /plataforma/incidentes/{id}/etapa`. The idempotency key is governed
 * by the content (`contextoIdempotente`): a retry of the same unanswered request reuses it and cannot declare twice.
 */
export function gestionDeIncidentes() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    declarar: (entrada: EntradaDeclararIncidente) =>
      firstValueFrom(http.post<IncidenteOperativo>(`${gateway}/plataforma/incidentes`, entrada, { context: contextoIdempotente() })),
    avanzar: (id: string, entrada: EntradaAvanzarEtapaDeIncidente) =>
      firstValueFrom(http.post<IncidenteOperativo>(`${gateway}/plataforma/incidentes/${encodeURIComponent(id)}/etapa`, entrada, { context: contextoIdempotente(`incidente:${id}:${entrada.hacia}`) })),
  }
}
