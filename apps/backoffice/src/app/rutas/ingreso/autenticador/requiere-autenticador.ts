import { inject } from '@angular/core'
import { toObservable } from '@angular/core/rxjs-interop'
import { Router, type CanMatchFn } from '@angular/router'
import { catchError, filter, map, of, switchMap, take } from 'rxjs'
import { Sesion } from '../../../nucleo/sesion'
import { EstadoDelAutenticador } from './dominio/factor-totp'

/** Where an operator without a confirmed TOTP is sent (outside the shell: no menu until the factor exists). */
export const RUTA_DEL_AUTENTICADOR = '/ingreso/autenticador'

/**
 * L2 · owner's decision: an operator without a confirmed TOTP enrols it with a QR on the first sign-in and cannot go
 * on until it is confirmed. Runs after `requiereSesion()` on the shell: without an open session it lets that guard
 * decide. If the status cannot be read (offline, 5xx) it fails CLOSED towards the enrolment screen, which explains the
 * error and lets the person retry. It hides, it does not protect (rule 95.6.1): the server decides every call.
 */
export function requiereAutenticador(): CanMatchFn {
  return (_ruta, segmentos) => {
    const sesion = inject(Sesion)
    const autenticador = inject(EstadoDelAutenticador)
    const router = inject(Router)
    const aEnrolar = () => router.createUrlTree([RUTA_DEL_AUTENTICADOR], { queryParams: { volverA: '/' + segmentos.map((s) => s.path).join('/') } })

    return toObservable(sesion.estado).pipe(
      filter((estado) => estado !== 'UNKNOWN' && estado !== 'RESTORING'),
      take(1),
      switchMap((estado) =>
        estado !== 'AUTHENTICATED'
          ? of(true)
          : autenticador.consultar().pipe(
              map((confirmado) => confirmado || aEnrolar()),
              catchError(() => of(aEnrolar())),
            ),
      ),
    )
  }
}
