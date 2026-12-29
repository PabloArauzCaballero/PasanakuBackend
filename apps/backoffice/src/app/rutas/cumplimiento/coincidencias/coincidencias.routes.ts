import type { CanMatchFn, Routes } from '@angular/router'

/** CU-143 paso 6a · la bandeja de coincidencias de negocios y la decisión sobre una. La guardia sale de las entradas de Cumplimiento. */
export function rutasDeCoincidencias(guardiaDe: (ruta: string) => CanMatchFn): Routes {
  return [
    {
      // CU-143 paso 6a · la bandeja y la decisión del oficial sobre una coincidencia en listas.
      path: 'coincidencias',
      pathMatch: 'full',
      canMatch: [guardiaDe('coincidencias')],
      loadComponent: () => import('./bandeja-de-coincidencias').then((m) => m.BandejaDeCoincidencias),
      title: 'Coincidencias de negocios · AportaYa',
    },
    {
      path: 'coincidencias/:cribadoId',
      canMatch: [guardiaDe('coincidencias')],
      loadComponent: () => import('./pantalla-de-coincidencia').then((m) => m.PantallaDeCoincidencia),
      title: 'Resolver la coincidencia · AportaYa',
    },
  ]
}
