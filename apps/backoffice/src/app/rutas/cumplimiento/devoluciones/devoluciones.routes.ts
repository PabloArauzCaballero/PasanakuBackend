import type { CanMatchFn, Routes } from '@angular/router'

/** CU-14 · R-BIL-65 · el permiso de una sola devolución de un negocio frenado. La guardia sale de las entradas de Cumplimiento. */
export function rutasDeDevoluciones(guardiaDe: (ruta: string) => CanMatchFn): Routes {
  return [
    {
      path: 'devoluciones',
      canMatch: [guardiaDe('devoluciones')],
      loadComponent: () => import('./pantalla-de-permiso-de-devolucion').then((m) => m.PantallaDePermisoDeDevolucion),
      title: 'Devoluciones en revisión · AportaYa',
    },
  ]
}
