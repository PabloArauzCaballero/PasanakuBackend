import { Routes } from '@angular/router'
import { requierePermiso } from '../../nucleo/permisos'

/** CU-161 · Soporte. Todas las pantallas exigen `TICKET_ATENDER`; el servidor lo vuelve a exigir en cada pedido. */
export const rutasSoporte: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'tickets' },
  {
    path: 'tickets',
    canMatch: [requierePermiso('TICKET_ATENDER')],
    loadComponent: () => import('./bandeja/pantalla-de-bandeja').then((m) => m.PantallaDeBandejaDeSoporte),
    title: 'Tickets de soporte · AportaYa',
  },
  {
    path: 'respuestas',
    canMatch: [requierePermiso('TICKET_ATENDER')],
    loadComponent: () => import('./respuestas/pantalla-de-respuestas').then((m) => m.PantallaDeRespuestas),
    title: 'Respuestas guardadas · AportaYa',
  },
  {
    path: 'tickets/:ticketId',
    canMatch: [requierePermiso('TICKET_ATENDER')],
    loadComponent: () => import('./ficha/pantalla-de-ticket').then((m) => m.PantallaDeTicket),
    title: 'Ticket · AportaYa',
  },
]
