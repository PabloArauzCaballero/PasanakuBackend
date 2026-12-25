import { HttpClient, httpResource } from '@angular/common/http'
import { inject, type Signal } from '@angular/core'
import type { Observable } from 'rxjs'
import type { EstadoDeInvitacionDeOperador } from 'clientes/angular/identidad'
import { GATEWAY } from '../../../nucleo/gateway'

export type { EstadoDeInvitacionDeOperador }

/** CU-197 · `GET /usuarios-internos/{id}/invitacion`: si el correo salió, se usó o venció. */
export function invitacionDeOperador(id: Signal<string>) {
  const gateway = inject(GATEWAY)
  return httpResource<EstadoDeInvitacionDeOperador>(() => `${gateway}/usuarios-internos/${encodeURIComponent(id())}/invitacion`)
}

/** Sin `Idempotency-Key`: el contrato no la pide y la espera entre envíos impide el correo repetido. */
export function reenviadorDeInvitacion(): (id: string, motivo: string) => Observable<EstadoDeInvitacionDeOperador> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (id, motivo) => http.post<EstadoDeInvitacionDeOperador>(`${gateway}/usuarios-internos/${encodeURIComponent(id)}/invitacion`, { motivo })
}

type Presentacion = { tono: 'ok' | 'info' | 'aviso' | 'error' | 'neutro'; texto: string; explicacion: string }

/** Qué se le dice a quien administra. «Enviada» no es «leída»: solo que el proveedor de correo la aceptó. */
export const PRESENTACION: Readonly<Record<EstadoDeInvitacionDeOperador['estado'], Presentacion>> = {
  SIN_INVITACION: { tono: 'aviso', texto: 'Sin invitación', explicacion: 'A esta persona todavía no se le mandó ninguna invitación.' },
  SIN_CONFIRMAR: { tono: 'error', texto: 'No salió', explicacion: 'El proveedor de correo no confirmó el envío. Volvé a mandarla.' },
  ENVIADA: { tono: 'info', texto: 'Enviada', explicacion: 'El correo salió. Falta que la persona abra el enlace; si no lo ve, que revise el correo no deseado.' },
  ACEPTADA: { tono: 'ok', texto: 'Aceptada', explicacion: 'La persona ya definió su clave.' },
  VENCIDA: { tono: 'aviso', texto: 'Vencida', explicacion: 'Pasó el plazo sin que se usara. Mandá una nueva.' },
  ANULADA: { tono: 'aviso', texto: 'Anulada', explicacion: 'El enlace se anuló, por ejemplo por demasiados intentos. Mandá una nueva.' },
}
