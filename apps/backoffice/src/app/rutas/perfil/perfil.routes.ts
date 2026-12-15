import { Routes } from '@angular/router'

/**
 * L2 · «Mi perfil» (under the shell, any open session). Today it holds the authenticator; the holder always comes
 * from the token, so there is no permission to check here.
 */
export const rutasPerfil: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'autenticador' },
  {
    path: 'autenticador',
    loadComponent: () => import('./pantalla-de-autenticador').then((m) => m.PantallaDeAutenticador),
    title: 'Mi autenticador · AportaYa',
  },
]
