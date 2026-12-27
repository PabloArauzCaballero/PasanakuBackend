import { Routes } from '@angular/router'
import { aterrizaje, requiereAlguno, requierePermiso } from '../../nucleo/permisos'

/** Soporte: los tickets y las respuestas guardadas (CU-161, `TICKET_ATENDER`; la ficha abre también a quien confirma un reclamo) y las votaciones (CU-63, `VOTACION_FRENAR`). El servidor vuelve a exigirlos en cada pedido. */
export const rutasSoporte: Routes = [
  { path: '', pathMatch: 'full', redirectTo: aterrizaje('soporte', 'tickets') },
  // La ficha va ANTES que la bandeja: el `canMatch` de `tickets` también corre para `tickets/:id` y redirigiría.
  {
    path: 'tickets/:ticketId',
    canMatch: [requiereAlguno('TICKET_ATENDER', 'RECLAMO_DE_ENTREGA_CONFIRMAR')],
    loadComponent: () => import('./ficha/pantalla-de-ticket').then((m) => m.PantallaDeTicket),
    title: 'Ticket · AportaYa',
  },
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
    path: 'votaciones',
    canMatch: [requierePermiso('VOTACION_FRENAR')],
    loadComponent: () => import('./votaciones/pantalla-de-votaciones').then((m) => m.PantallaDeVotaciones),
    title: 'Votaciones · AportaYa',
  },
]
