import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { EntradaDecisionDeRecuperacion, RecuperacionAsistida, SalidaRecuperacionesAsistidas } from 'clientes/angular/identidad'
import { GATEWAY } from '../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../nucleo/tabla/cursor'
import { cursorDe, pedirJson } from '../../operacion/dominio/bandeja-por-cursor'
import type { AtaduraSinMonto } from '../../sistemas/dominio/paso-de-seguridad-v2'

export type { RecuperacionAsistida }

/** CU-09 §4b · dos firmas de dos personas distintas; el servidor y la base lo exigen, acá solo se ofrece lo que cada una puede. */
export const PERMISO_DE_VERIFICAR = 'RECUPERACION_PERSONA_VERIFICAR'
export const PERMISO_DE_APROBAR = 'RECUPERACION_PERSONA_APROBAR'
export type FirmaAsistida = 'verificacion' | 'aprobacion' | 'rechazo' | 'reapertura'
export const CARAS = ['ANVERSO', 'REVERSO', 'SELFIE'] as const
export type CaraAsistida = (typeof CARAS)[number]

const ACTOS = { verificacion: 'VERIFICAR_RECUPERACION_DE_PERSONA', aprobacion: 'APROBAR_RECUPERACION_DE_PERSONA', reapertura: 'APROBAR_RECUPERACION_DE_PERSONA' } as const

/** Verificar y aprobar se firman atados a ESE pedido; rechazar no firma nada. */
export const ataduraDeAsistida = (id: string, firma: FirmaAsistida): AtaduraSinMonto | null =>
  firma === 'rechazo' ? null : { acto: ACTOS[firma], recurso: id.toLowerCase() }

export function pedidorDeAsistidas(): PedirPorCursor<RecuperacionAsistida, { a: string; b: string }> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return async ({ limite, cursor, filtros }) => {
    const p = await pedirJson<SalidaRecuperacionesAsistidas>(http, `${gateway}/recuperaciones-asistidas`, {
      estado: filtros['estado'],
      limite,
      antesDe: cursor?.a,
      antesDeId: cursor?.b,
    })
    return { items: p.items, siguiente: cursorDe(p.items, p.siguienteAntesDe, p.siguienteAntesDeId) }
  }
}

export function crearDecidirAsistida(): (id: string, firma: FirmaAsistida, entrada: EntradaDecisionDeRecuperacion) => Observable<RecuperacionAsistida> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (id, firma, entrada) => {
    const pedido = encodeURIComponent(id)
    // Las rutas escritas enteras: el barrido de contratos las compara contra identidad.yaml.
    if (firma === 'verificacion') return http.post<RecuperacionAsistida>(`${gateway}/recuperaciones-asistidas/${pedido}/verificacion`, entrada)
    if (firma === 'aprobacion') return http.post<RecuperacionAsistida>(`${gateway}/recuperaciones-asistidas/${pedido}/aprobacion`, entrada)
    if (firma === 'reapertura') return http.post<RecuperacionAsistida>(`${gateway}/recuperaciones-asistidas/${pedido}/reapertura`, entrada)
    return http.post<RecuperacionAsistida>(`${gateway}/recuperaciones-asistidas/${pedido}/rechazo`, entrada)
  }
}

/** Los bytes y no un enlace: la foto exige permiso y un `<img src>` no manda el token (igual que en el expediente). */
export function crearPedirFotoAsistida(): (id: string, cara: CaraAsistida) => Observable<Blob> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (id, cara) => http.get(`${gateway}/recuperaciones-asistidas/${encodeURIComponent(id)}/fotos/${cara}`, { responseType: 'blob' })
}
