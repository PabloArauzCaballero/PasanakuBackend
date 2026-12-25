import { HttpClient, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { EntradaInvitacionAlPortal, UsuarioDelSocio } from 'clientes/angular/publicidad'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { conClave } from '../../../nucleo/interceptores'
import type { Plano } from '../../../nucleo/plano'
import { crearUrlDelSocio } from '../../../nucleo/url-del-socio'
import { cuerpoDe, type Acceso } from './permisos'

type U = Observable<Plano<UsuarioDelSocio>>

/**
 * CU-145 · los usuarios del negocio (`publicidad.yaml` 3.0.0). Cambiar el acceso viaja con la `version` que se leyó: si otra
 * persona lo cambió antes, 409 AP-CU145-12 y no se pisa. Cada operación lleva su `Idempotency-Key`.
 */
export function crearApiDeUsuarios() {
  const http = inject(HttpClient)
  const url = crearUrlDelSocio()
  const ruta = (sufijo = ''): string => url(`/usuarios${sufijo}`) ?? ''
  const id = encodeURIComponent
  return {
    invitar: (persona: Pick<Plano<EntradaInvitacionAlPortal>, 'nombre' | 'correo' | 'telefono' | 'fechaNacimiento'>, acceso: Acceso, clave: string): U =>
      http.post<Plano<UsuarioDelSocio>>(ruta(), { ...persona, ...cuerpoDe(acceso) }, conClave(clave)),
    cambiarAcceso: (rep: string, version: number, acceso: Acceso, clave: string): U =>
      http.patch<Plano<UsuarioDelSocio>>(ruta(`/${id(rep)}`), { version, ...cuerpoDe(acceso) }, conClave(clave)),
    reenviar: (rep: string, clave: string): U => http.post<Plano<UsuarioDelSocio>>(ruta(`/${id(rep)}/reenvio`), {}, conClave(clave)),
    revocar: (rep: string, clave: string): U => http.post<Plano<UsuarioDelSocio>>(ruta(`/${id(rep)}/revocacion`), {}, conClave(clave)),
  }
}

export type Sucursal = { sucursalId: string; nombre: string; estado: 'ACTIVA' | 'INACTIVA' }
/** Las sucursales del negocio (CU-168). Se piden recién al abrir el editor. */
export function recursoDeSucursales(pedir: () => boolean) {
  const url = crearUrlDelSocio()
  return httpResource<{ items: Sucursal[] }>(() => (pedir() ? url('/sucursales') : undefined))
}

/** Los rechazos nuevos de CU-145, en palabras del portal; el resto, del catálogo general. */
const TEXTOS: Readonly<Record<string, string>> = {
  'AP-CU145-02': 'Todavía no se pueden invitar usuarios: tu negocio tiene que estar activo y con un paquete.',
  'AP-CU145-03': 'No tenés permiso para administrar a los usuarios.',
  'AP-CU145-09': 'Esa persona todavía no tiene cuenta: completá su teléfono y su fecha de nacimiento.',
  'AP-CU145-10': 'No pudimos abrir la cuenta con esos datos. Revisalos con la persona.',
  'AP-CU145-11': 'No podés dar un permiso o una sucursal que vos no tenés, ni cambiar a quien puede más que vos.',
  'AP-CU145-12': 'Otra persona cambió este acceso mientras lo editabas. No guardamos nada para no pisar su cambio.',
  'AP-CU145-13': 'Tu paquete no admite más usuarios. Quitale el acceso a alguien o pedí un paquete más grande.',
  'AP-CU145-14': 'Esa sucursal no es de tu negocio. Actualizá la pantalla y elegí de nuevo.',
  'AP-CU145-16': 'La billetera y la cuenta bancaria son de todo el negocio: solo las puede manejar quien trabaja en todas las sucursales.',
  'AP-CU145-15': 'Ya le mandamos varias invitaciones hoy a esa persona. Probá de nuevo mañana.',
}
export const enPalabras = (e: ErrorTraducido): ErrorTraducido => (e.codigo && TEXTOS[e.codigo] ? { ...e, mensaje: TEXTOS[e.codigo]! } : e)
