import { Routes } from '@angular/router'
import { requiereAlguno, requierePermiso } from '../../nucleo/permisos'

/** CU-161 · Soporte. Las pantallas exigen `TICKET_ATENDER` (la ficha abre también a quien confirma un reclamo); el servidor lo vuelve a exigir en cada pedido. */
export const rutasSoporte: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'tickets' },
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
]
