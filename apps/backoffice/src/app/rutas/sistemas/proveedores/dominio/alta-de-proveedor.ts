import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { EntradaProveedorDeMensajeria } from 'clientes/angular/notificaciones/model/entradaProveedorDeMensajeria'
import type { ProveedorDeMensajeriaResumen } from 'clientes/angular/notificaciones/model/proveedorDeMensajeriaResumen'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'

export type { ProveedorDeMensajeriaResumen }

/** El cuerpo tal como lo arma el formulario: `canales` como lista (el JSON del contrato es un arreglo sin repetidos). */
export type AltaDeProveedor = Omit<EntradaProveedorDeMensajeria, 'canales'> & { canales: string[] }

/**
 * L11 · `darDeAltaProveedorDeMensajeria` (`POST /notificaciones/proveedores`, ADMIN_PLATAFORMA, `Idempotency-Key`
 * gobernada por el contenido: un reintento del mismo envío no da de alta dos veces). El proveedor nace INACTIVO.
 * `referenciaCredenciales` es el NOMBRE del secreto en el entorno, nunca su valor.
 */
export const darDeAltaProveedor = (http: HttpClient, gateway: string, alta: AltaDeProveedor): Observable<ProveedorDeMensajeriaResumen> =>
  http.post<ProveedorDeMensajeriaResumen>(`${gateway}/notificaciones/proveedores`, alta, { context: contextoIdempotente() })

export function creadorDeProveedor(): (alta: AltaDeProveedor) => Observable<ProveedorDeMensajeriaResumen> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (alta) => darDeAltaProveedor(http, gateway, alta)
}
