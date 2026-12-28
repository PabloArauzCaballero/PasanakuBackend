import { HttpClient, httpResource } from '@angular/common/http'
import { inject, type Signal } from '@angular/core'
import { DefaultService } from 'clientes/angular/grupos/api/default.service'
import type { FrenoDeVotacion } from 'clientes/angular/grupos/model/frenoDeVotacion'
import type { VotacionDeBackoffice } from 'clientes/angular/grupos/model/votacionDeBackoffice'
import { firstValueFrom } from 'rxjs'
import { mensajeDe, type ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'

export type Votacion = VotacionDeBackoffice
export type EstadoDeVotacion = `${VotacionDeBackoffice['estado']}`
export type TipoDeVotacion = `${VotacionDeBackoffice['tipo']}`

export const TEXTO_MINIMO = 3
export const TEXTO_MAXIMO = 120
export const MOTIVO_MINIMO = 10
export const MOTIVO_MAXIMO = 500

/** Ya no se puede detener: lo que se ve quedó viejo y hay que volver a buscar. */
export const NO_SE_PUEDE_FRENAR = 'AP-CU63-11'
const ERRORES: Readonly<Record<string, string>> = {
  [NO_SE_PUEDE_FRENAR]: 'Esta votación ya terminó o ya la detuvo otra persona. Actualizamos la lista.',
}

export type Busqueda = { texto: string; soloAbiertas: boolean }

/** `GET /acuerdos/votaciones` (CU-63). Sin búsqueda no pide nada: el contrato exige texto. */
export function votacionesDe(busqueda: Signal<Busqueda | null>) {
  const gateway = inject(GATEWAY)
  return httpResource<Votacion[]>(() => {
    const b = busqueda()
    return b ? { url: `${gateway}/acuerdos/votaciones`, params: { texto: b.texto, soloAbiertas: b.soloAbiertas } } : undefined
  })
}

/** `POST /acuerdos/{acuerdoId}/freno`. Debe llamarse en contexto de inyección. */
export function frenoDeVotaciones() {
  const api = new DefaultService(inject(HttpClient), inject(GATEWAY))
  return (acuerdoId: string, clave: string, motivo: string): Promise<FrenoDeVotacion> => firstValueFrom(api.frenarVotacion(acuerdoId, clave, { motivo }))
}

export function traducir(e: unknown): ErrorTraducido {
  if (e && typeof e === 'object' && typeof (e as ErrorTraducido).mensaje === 'string') {
    const t = e as ErrorTraducido
    const propio = t.codigo ? ERRORES[t.codigo] : undefined
    return propio ? { ...t, mensaje: propio } : t
  }
  return { mensaje: mensajeDe(undefined, 500) }
}
