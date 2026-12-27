import type { CanMatchFn, Routes } from '@angular/router'

/** Las rutas de descargos, sin aviso y anulaciones. La guardia la arma `cumplimiento.routes.ts` con la lista del menú. */
export const rutasDeDescargos = (guardiaDe: (ruta: string) => CanMatchFn): Routes => [
  {
    // P-12 · Cumplimiento resuelve un descargo, leído el expediente (garantia 1.6.0). `full` por el mismo motivo que `casos`.
    path: 'descargos',
    pathMatch: 'full',
    canMatch: [guardiaDe('descargos')],
    loadComponent: () => import('./bandeja-de-descargos').then((m) => m.BandejaDeDescargos),
    title: 'Descargos por resolver · AportaYa',
  },
  {
    // R-GAR-21 · antes que `:expedienteId`, que si no la tomaría como un identificador.
    path: 'descargos/sin-aviso',
    canMatch: [guardiaDe('descargos/sin-aviso')],
    loadComponent: () => import('./expedientes-sin-aviso').then((m) => m.ExpedientesSinAviso),
    title: 'Expedientes sin aviso · AportaYa',
  },
  {
    // R-GAR-32 · anular con dos personas. Antes que `descargos/:expedienteId`, como `sin-aviso`.
    path: 'descargos/anulaciones',
    pathMatch: 'full',
    canMatch: [guardiaDe('descargos/anulaciones')],
    loadComponent: () => import('./bandeja-de-anulaciones').then((m) => m.BandejaDeAnulaciones),
    title: 'Anulaciones por confirmar · AportaYa',
  },
  {
    path: 'descargos/anulaciones/:expedienteId',
    canMatch: [guardiaDe('descargos/anulaciones')],
    loadComponent: () => import('./pantalla-de-anulacion').then((m) => m.PantallaDeAnulacion),
    title: 'Anular el expediente · AportaYa',
  },
  {
    path: 'descargos/:expedienteId',
    canMatch: [guardiaDe('descargos')],
    loadComponent: () => import('./pantalla-de-descargo').then((m) => m.PantallaDeDescargo),
    title: 'Descargo del expediente · AportaYa',
  },
]
