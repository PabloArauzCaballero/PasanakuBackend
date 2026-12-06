import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { EntradaAutenticacion, EntradaCompletarInvitacion, SalidaAutenticacion, SalidaCompletarInvitacion, SalidaConsultaInvitacion, SalidaInicioEnrolamientoTotp } from 'clientes/angular/identidad'
import { GATEWAY } from '../../../nucleo/gateway'
import { publica } from '../../../nucleo/interceptores'
import type { Plano } from '../../../nucleo/plano'

export type { SalidaAutenticacion, SalidaCompletarInvitacion, SalidaConsultaInvitacion, SalidaInicioEnrolamientoTotp }

/**
 * Identidad para el socio (A3 del plan): ingreso por CU-04 (`POST /sesiones`, `plataforma=WEB`, factor TOTP) e
 * invitación por `/cuenta/invitacion/*` (CU-145: el alcance `INVITACION_SOCIO` lo emite identidad). Son públicas: un
 * 401 ahí no es «tu sesión venció» y no dispara refresco. El token de invitación viaja en el cuerpo, nunca en la URL.
 */
export type PuertoDeAcceso = {
  autenticar: (entrada: Plano<EntradaAutenticacion>) => Observable<SalidaAutenticacion>
  consultarInvitacion: (token: string) => Observable<SalidaConsultaInvitacion>
  iniciarFactor: (token: string) => Observable<SalidaInicioEnrolamientoTotp>
  completarInvitacion: (entrada: EntradaCompletarInvitacion) => Observable<SalidaCompletarInvitacion>
}

export function crearAcceso(): PuertoDeAcceso {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    autenticar: (entrada) => http.post<SalidaAutenticacion>(`${gateway}/sesiones`, entrada, { ...publica(), withCredentials: true }),
    consultarInvitacion: (token) => http.post<SalidaConsultaInvitacion>(`${gateway}/cuenta/invitacion/consultar`, { token }, publica()),
    iniciarFactor: (token) => http.post<SalidaInicioEnrolamientoTotp>(`${gateway}/cuenta/invitacion/factor`, { token }, publica()),
    completarInvitacion: (entrada) => http.post<SalidaCompletarInvitacion>(`${gateway}/cuenta/invitacion/completar`, entrada, publica()),
  }
}

/** La huella del navegador para `huellaDispositivo`: aleatoria por pestaña y solo en memoria (mismo criterio que el backoffice). */
let huella: string | null = null
export function huellaDeEstaPestana(): string {
  huella ??= crypto.randomUUID()
  return huella
}
