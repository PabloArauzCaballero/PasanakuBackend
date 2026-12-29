import { CanMatchFn, Routes } from '@angular/router'

/** CU-07 · la cola de pedidos sobre datos personales y su atención. */
export const rutasDeDerechos = (guardiaDe: (ruta: string) => CanMatchFn): Routes => [
  {
    // `full` por el mismo motivo que `casos`.
    path: 'derechos',
    pathMatch: 'full',
    canMatch: [guardiaDe('derechos')],
    loadComponent: () => import('./bandeja-de-derechos').then((m) => m.BandejaDeDerechos),
    title: 'Derechos sobre datos personales · AportaYa',
  },
  {
    path: 'derechos/:solicitudId',
    canMatch: [guardiaDe('derechos')],
    loadComponent: () => import('./pantalla-de-derecho').then((m) => m.PantallaDeDerecho),
    title: 'Pedido sobre datos personales · AportaYa',
  },
]
