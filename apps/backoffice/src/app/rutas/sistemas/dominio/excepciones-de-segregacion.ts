import { HttpClient, httpResource } from '@angular/common/http'
import { inject, type Signal } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

/** Excepción temporal de segregación con segunda persona (CU-08, ADR-095). Los tipos son los de `identidad.yaml`. */
export type ParIncompatible = { permisoUno: string; permisoOtro: string; admiteExcepcion: boolean }
export type ConflictoDeRol = { pares: ParIncompatible[]; admiteExcepcion: boolean }
export type ExcepcionDeSegregacion = {
  id: string
  usuarioId: string
  rolId: string
  rolCodigo: string
  usuarioNombre?: string | null
  pedidaPorNombre?: string | null
  estado: 'PENDIENTE' | 'APROBADA' | 'RECHAZADA' | 'VENCIDA'
  motivo: string
  pedidaPor: string
  pedidaEn: string
  venceEn: string
}
export type EntradaDeExcepcion = { usuarioId: string; rolId: string; venceEn: string; motivo: string; evidenciaMfa: string }
export type EntradaDeResolucion = { motivo: string; evidenciaMfa: string }

/** No pide nada hasta que haya un rol elegido. */
export function conflictoDeRol(usuarioId: Signal<string>, rolId: Signal<string>) {
  const gateway = inject(GATEWAY)
  return httpResource<ConflictoDeRol>(() => (rolId() ? `${gateway}/roles/excepciones/conflicto?usuarioId=${usuarioId()}&rolId=${rolId()}` : undefined))
}

export function excepcionesDeSegregacion() {
  const gateway = inject(GATEWAY)
  return httpResource<ExcepcionDeSegregacion[]>(() => `${gateway}/roles/excepciones`)
}

export function accionesDeExcepciones() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const post = (ruta: string, cuerpo: object): Observable<ExcepcionDeSegregacion> => http.post<ExcepcionDeSegregacion>(`${gateway}${ruta}`, cuerpo, { context: contextoIdempotente() })
  return {
    pedir: (entrada: EntradaDeExcepcion) => post('/roles/excepciones', entrada),
    aprobar: (excepcionId: string, entrada: EntradaDeResolucion) => post(`/roles/excepciones/${excepcionId}/aprobacion`, entrada),
    rechazar: (excepcionId: string, entrada: EntradaDeResolucion) => post(`/roles/excepciones/${excepcionId}/rechazo`, entrada),
  }
}
