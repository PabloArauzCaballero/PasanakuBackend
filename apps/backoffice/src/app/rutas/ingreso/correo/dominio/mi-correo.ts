import { HttpClient } from '@angular/common/http'
import { inject, Injectable } from '@angular/core'
import { map, of, tap, type Observable } from 'rxjs'
import type { SalidaEstadoDeMiCorreo, VerificacionCorreoSolicitada } from 'clientes/angular/identidad'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { GATEWAY } from '../../../../nucleo/gateway'
import { Sesion } from '../../../../nucleo/sesion'

export type { SalidaEstadoDeMiCorreo, VerificacionCorreoSolicitada }

/** CU-194 · el correo de la cuenta que ingresó. Ni la cuenta ni la dirección viajan en el pedido: salen del token. */
export type PuertoDeMiCorreo = {
  estado: () => Observable<SalidaEstadoDeMiCorreo>
  enviarCodigo: () => Observable<VerificacionCorreoSolicitada>
  confirmar: (verificacionId: string, codigo: string) => Observable<SalidaEstadoDeMiCorreo>
}

export function crearMiCorreo(): PuertoDeMiCorreo {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/sesion/correo`
  return {
    estado: () => http.get<SalidaEstadoDeMiCorreo>(base),
    enviarCodigo: () => http.post<VerificacionCorreoSolicitada>(`${base}/codigo`, null),
    confirmar: (verificacionId, codigo) => http.post<SalidaEstadoDeMiCorreo>(`${base}/confirmacion`, { verificacionId, codigo }),
  }
}

/**
 * Si quien ingresó ya resolvió su correo en esta sesión: confirmado, o pospuesto porque el correo no llegaba. Se recuerda
 * por persona (`sub`) para no preguntar en cada navegación. Posponer dura lo que la pestaña: el próximo ingreso lo pide.
 */
@Injectable({ providedIn: 'root' })
export class EstadoDeMiCorreo {
  private readonly sesion = inject(Sesion)
  private readonly api = crearMiCorreo()
  private resuelto: { sujeto: string | null } | null = null

  /** Si puede pasar al backoffice sin ver el pedido. */
  consultar(): Observable<boolean> {
    if (this.resuelto?.sujeto === this.sesion.sujeto()) return of(true)
    return this.api.estado().pipe(
      map((e) => e.confirmado === true),
      tap((confirmado) => { if (confirmado) this.resolver() }),
    )
  }

  resolver(): void {
    this.resuelto = { sujeto: this.sesion.sujeto() }
  }
}

export type ErrorDeMiCorreo = {
  mensaje: string
  /** El error es del código escrito: va en su campo. */
  delCodigo?: boolean
  /** El código ya no sirve: hay que pedir otro. */
  pedirOtro?: boolean
  trazaId?: string
}

const DEL_ENVIO: Readonly<Record<string, string>> = {
  'AP-CU01-07': 'No pudimos mandarte el correo. Probá de nuevo en un minuto o seguí y confirmalo la próxima vez.',
  'AP-CU01-08': 'Ya pediste varios códigos. Esperá un rato antes de pedir otro, o seguí y confirmalo la próxima vez.',
  'AP-CU194-01': 'Tu cuenta no tiene un correo cargado. Pedile a quien administra los accesos que lo cargue; mientras tanto podés seguir.',
}

const DEL_CODIGO: Readonly<Record<string, ErrorDeMiCorreo>> = {
  'AP-CU01-09': { delCodigo: true, mensaje: 'Ese código no es correcto o ya no sirve. Revisá el último correo que te mandamos o pedí otro código.' },
  'AP-CU01-10': { pedirOtro: true, mensaje: 'Ese código venció. Pedí uno nuevo.' },
  'AP-CU194-01': { pedirOtro: true, mensaje: DEL_ENVIO['AP-CU194-01']! },
}

const sinRespuesta = (e: ErrorTraducido) => e.sinConexion || e.tiempoAgotado || (e.estado ?? 0) === 0 || (e.estado ?? 0) >= 500

export function errorAlEnviar(e: ErrorTraducido): ErrorDeMiCorreo {
  const conocido = e.codigo ? DEL_ENVIO[e.codigo] : undefined
  if (conocido) return { mensaje: conocido, trazaId: e.trazaId }
  if (e.estado === 429) return { mensaje: DEL_ENVIO['AP-CU01-08']!, trazaId: e.trazaId }
  return { mensaje: 'No pudimos pedir el código. Probá de nuevo en un momento o seguí y confirmalo la próxima vez.', trazaId: e.trazaId }
}

export function errorAlConfirmar(e: ErrorTraducido): ErrorDeMiCorreo {
  const conocido = e.codigo ? DEL_CODIGO[e.codigo] : undefined
  if (conocido) return { ...conocido, trazaId: e.trazaId }
  if (sinRespuesta(e)) return { mensaje: 'No pudimos saber si quedó confirmado. Lo que escribiste sigue acá: probá de nuevo en un momento.', trazaId: e.trazaId }
  if (e.estado === 400) return { delCodigo: true, mensaje: 'El código tiene 6 dígitos: completalo para seguir.', trazaId: e.trazaId }
  if (e.estado === 429) return { mensaje: 'Hiciste demasiados intentos seguidos. Esperá unos minutos antes de volver a probar.', trazaId: e.trazaId }
  return { mensaje: 'Algo salió mal de nuestro lado. Probá de nuevo en un momento.', trazaId: e.trazaId }
}
