import { inject } from '@angular/core'
import { toObservable } from '@angular/core/rxjs-interop'
import { Router, type CanMatchFn } from '@angular/router'
import { catchError, filter, map, of, switchMap, take } from 'rxjs'
import { Sesion } from '../../../nucleo/sesion'
import { EstadoDeMiCorreo } from './dominio/mi-correo'

/** Adonde va quien ingresó sin haber confirmado nunca el correo de su cuenta (fuera del shell). */
export const RUTA_DE_MI_CORREO = '/ingreso/correo'

/**
 * CU-194 · Antes de entrar se le pide confirmar su correo: sin eso no recibe ningún aviso de seguridad. Corre después de
 * `requiereAutenticador()`. Al revés que ese, si no se puede leer el estado deja pasar: es un aviso para la persona, no un
 * control de acceso, y nadie se queda afuera porque falle el correo.
 */
export function requiereCorreoConfirmado(): CanMatchFn {
  return (_ruta, segmentos) => {
    const sesion = inject(Sesion)
    const correo = inject(EstadoDeMiCorreo)
    const router = inject(Router)

    return toObservable(sesion.estado).pipe(
      filter((estado) => estado !== 'UNKNOWN' && estado !== 'RESTORING'),
      take(1),
      switchMap((estado) =>
        estado !== 'AUTHENTICATED'
          ? of(true)
          : correo.consultar().pipe(
              map((listo) => listo || router.createUrlTree([RUTA_DE_MI_CORREO], { queryParams: { volverA: '/' + segmentos.map((s) => s.path).join('/') } })),
              catchError(() => of(true)),
            ),
      ),
    )
  }
}
