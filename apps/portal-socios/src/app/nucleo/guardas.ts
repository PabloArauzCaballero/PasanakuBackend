import { inject } from '@angular/core'
import { type CanMatchFn, Router } from '@angular/router'
import { permite, type Vista } from './roles'
import { Sesion } from './sesion'
import { SocioActivo } from './socio-activo'

/** Sin sesión, al ingreso. La sesión real la exige el servidor en cada petición: esto solo ordena la navegación. */
export const conSesion: CanMatchFn = () => inject(Sesion).abierta() || inject(Router).createUrlTree(['/ingreso'])

/** Sin sesión, al ingreso; con sesión, el ingreso no tiene sentido y va al portal. */
export const sinSesion: CanMatchFn = () => !inject(Sesion).abierta() || inject(Router).createUrlTree(['/'])

/**
 * La vista solo para los roles que la matriz permite. Mientras la lista de socios carga, se deja pasar: la vista muestra
 * su propio «cargando» y el servidor rechaza igual (403) si el rol no alcanza. No es una barrera de autorización.
 */
export function paraRol(vista: Vista): CanMatchFn {
  return () => {
    const socio = inject(SocioActivo)
    if (!socio.socio()) return true
    return permite(vista, socio.rol()) || inject(Router).createUrlTree(['/sin-acceso'])
  }
}
