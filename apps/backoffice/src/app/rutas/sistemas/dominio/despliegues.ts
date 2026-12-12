import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { firstValueFrom } from 'rxjs'
import type { DespliegueRegistrado, HistorialDeDespliegues } from 'clientes/angular/auditoria'
import { GATEWAY } from '../../../nucleo/gateway'
import type { Despliegue, DespliguesEInterruptores, PuertoDespliegues } from './puertos'

/** Window of the history, in days: what the bars and the timeline cover. */
export const DIAS_DE_HISTORIAL = 30

// By text with type-only imports, same reason as `salud-de-servicios.ts`.
const ESTADO: Readonly<Record<string, Despliegue['estado']>> = { EXITOSO: 'exitoso', FALLIDO: 'fallido', CANCELADO: 'cancelado' }

/**
 * L6 · Sistemas › Despliegues with the REAL deployments of `auditoria.despliegue_registrado`
 * (`GET /plataforma/despliegues`). No switches: there is no feature-flag model on the server, so the adapter returns
 * none and the screen says they are not available instead of simulating them. An unknown result from a newer
 * contract is shown as failed: it is the cautious reading.
 */
export function filasDeDespliegues(h: HistorialDeDespliegues): DespliguesEInterruptores {
  return {
    despliegues: h.items.map((d: DespliegueRegistrado) => ({
      id: d.id,
      servicio: d.servicio,
      version: d.sha ? d.sha.slice(0, 7) : '—',
      desplegadoEl: formatearFecha(d.terminadoEn),
      desplegadoPor: d.desplegadoPor,
      estado: ESTADO[d.resultado] ?? 'fallido',
      terminadoIso: d.terminadoEn,
    })),
    interruptores: [],
    ventana: { desdeIso: h.desde, hastaIso: h.hasta },
  }
}

export function puertoDespliegues(): PuertoDespliegues {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    obtener: async () =>
      filasDeDespliegues(await firstValueFrom(http.get<HistorialDeDespliegues>(`${gateway}/plataforma/despliegues?dias=${DIAS_DE_HISTORIAL}`))),
  }
}
