import { HttpErrorResponse } from '@angular/common/http'
import { inject } from '@angular/core'
import { catchError, firstValueFrom, map, of, timeout } from 'rxjs'
import { RefrescoDeSesion } from './refresco-de-sesion'
import { Sesion } from './sesion'

export const PLAZO_DE_ARRANQUE_MS = 5000

/**
 * Antes de montar cualquier ruta se intenta restaurar la sesión con la cookie de refresco. Un 401 es «no hay sesión»
 * (ANONIMA, va al ingreso); cualquier otra falla es FALLO: no sabemos, y el ingreso lo dice en vez de mentir.
 */
export async function restaurarSesion(sesion: Sesion, refresco: RefrescoDeSesion): Promise<void> {
  sesion.restaurando()
  const r = await firstValueFrom(
    refresco.refrescar().pipe(
      timeout(PLAZO_DE_ARRANQUE_MS),
      map((s) => ({ ok: true as const, acceso: s.acceso })),
      catchError((error: unknown) => of({ ok: false as const, error })),
    ),
  )
  if (r.ok) sesion.abrir(r.acceso)
  else if (r.error instanceof HttpErrorResponse && r.error.status === 401) sesion.cerrar()
  else sesion.fallo()
}

export function inicializarSesion(): () => Promise<void> {
  return () => restaurarSesion(inject(Sesion), inject(RefrescoDeSesion))
}
