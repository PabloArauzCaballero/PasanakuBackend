import { Routes } from '@angular/router'

/** CU-185 · la sección la abre `ver:enlaces` (`app.routes.ts`); qué se puede hacer adentro lo decide cada permiso y lo exige el servidor. */
export const rutasEnlaces: Routes = [
  {
    path: '',
    pathMatch: 'full',
    loadComponent: () => import('./cortos/pantalla-de-enlaces').then((m) => m.PantallaDeEnlaces),
    title: 'Enlaces cortos · AportaYa',
  },
  {
    path: ':enlaceId',
    loadComponent: () => import('./cortos/ficha-de-enlace').then((m) => m.FichaDeEnlace),
    title: 'Enlace · AportaYa',
  },
]
