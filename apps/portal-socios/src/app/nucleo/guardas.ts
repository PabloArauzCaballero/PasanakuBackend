import { computed, inject, Injector } from '@angular/core'
import { toObservable } from '@angular/core/rxjs-interop'
import { filter, map, of, take, timeout } from 'rxjs'
import { PLAZO_DE_ARRANQUE_MS } from './arranque'
import { type CanMatchFn, Router } from '@angular/router'
import { MENU } from './menu'
import { permite, type Vista } from './roles'
import { Sesion } from './sesion'
import { SocioActivo } from './socio-activo'

/** Sin sesión, al ingreso. La sesión real la exige el servidor en cada petición: esto solo ordena la navegación. */
export const conSesion: CanMatchFn = () => inject(Sesion).abierta() || inject(Router).createUrlTree(['/ingreso'])

/** Sin sesión, al ingreso; con sesión, el ingreso no tiene sentido y va al portal. */
export const sinSesion: CanMatchFn = () => !inject(Sesion).abierta() || inject(Router).createUrlTree(['/'])

/**
 * La vista solo para quien tiene su permiso. Con un enlace directo (recarga, marcador), la lista de socios
 * todavía viaja: la guarda la espera (hasta el plazo de arranque) para no mostrar ni un instante lo que esa persona
 * no puede. Si la lista falla o no hay socio elegido, deja pasar: la vista explica su estado y el servidor rechaza igual
 * (403). No es una barrera de autorización (95.6.1): solo ordena la navegación.
 */
export function paraRol(vista: Vista): CanMatchFn {
  return () => {
    const socio = inject(SocioActivo)
    const router = inject(Router)
    // Analítica es la vista de llegada: quien no la tiene va a la primera que sí, no a un cartel de «sin acceso».
    const enSuLugar = () => {
      const otra = vista === 'analitica' ? MENU.flatMap((g) => g.entradas).find((e) => socio.puede(e.vista)) : undefined
      return router.createUrlTree([otra?.ruta ?? '/sin-acceso'])
    }
    const decidir = () => !socio.socio() || permite(vista, socio.permisos()) || enSuLugar()
    const resuelta = () => socio.mios.hasValue() || !!socio.mios.error()
    if (resuelta()) return decidir()
    return toObservable(computed(resuelta), { injector: inject(Injector) }).pipe(
      filter(Boolean),
      take(1),
      timeout({ first: PLAZO_DE_ARRANQUE_MS, with: () => of(true) }),
      map(decidir),
    )
  }
}
