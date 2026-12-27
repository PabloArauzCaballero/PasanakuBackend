import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { EntradaResolucionDeTarea } from 'clientes/angular/cumplimiento/model/entradaResolucionDeTarea'
import type { PaginaDeTareasDeReclamo } from 'clientes/angular/cumplimiento/model/paginaDeTareasDeReclamo'
import type { TareaDeReclamo } from 'clientes/angular/cumplimiento/model/tareaDeReclamo'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { pedirJson } from './bandeja-por-cursor'

export type { TareaDeReclamo }
export type Decision = `${EntradaResolucionDeTarea['decision']}`

/** El mínimo y el máximo que acepta el contrato para la nota. */
export const NOTA_MINIMA = 20
export const NOTA_MAXIMA = 500

export type PaginaDeTareas = { readonly items: readonly TareaDeReclamo[]; readonly hayMas: boolean }

/**
 * CU-52 · R-CON-09 — lo que queda por hacer cuando se rechaza una devolución pedida por un reclamo. El orden (urgentes
 * primero, después por fecha límite) es del servidor. Todo exige RECLAMO_ATENDER. Tomar y resolver no llevan
 * `Idempotency-Key`: el contrato dice que repetirlos la misma persona responde lo mismo.
 */
export function tareasDeReclamo() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const base = `${gateway}/reclamos/tareas`
  return {
    pedir: (desde?: TareaDeReclamo, reclamoId?: string): Promise<PaginaDeTareas> =>
      pedirJson<PaginaDeTareasDeReclamo>(http, base, {
        reclamoId,
        despuesDeUrgente: desde ? String(desde.urgente) : undefined,
        despuesDeVence: desde?.venceEn,
        despuesDeId: desde?.tareaId,
      }),
    tomar: (id: string) => firstValueFrom(http.post<TareaDeReclamo>(`${base}/${id}/toma`, null)),
    resolver: (id: string, decision: Decision, nota: string) => firstValueFrom(http.post<TareaDeReclamo>(`${base}/${id}/resolucion`, { decision, nota })),
  }
}
