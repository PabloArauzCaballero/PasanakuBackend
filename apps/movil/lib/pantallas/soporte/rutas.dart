import 'package:go_router/go_router.dart';

import 'pantalla_centro_de_ayuda.dart';
import 'tickets/pantalla_mis_tickets.dart';
import 'tickets/pantalla_nuevo_ticket.dart';
import 'tickets/pantalla_ticket.dart';
import 'tickets/ticket.dart';

/// Las rutas del dominio soporte: el centro de tutoriales, que es la quinta pestaña.
///
/// El hueco que este directorio declaraba —«queda vacío hasta que aparezca una pantalla
/// de soporte que no sea un caso de uso de `pasanaku` (p. ej. centro de ayuda)»— es
/// exactamente esto. Desde CU-160 también los tickets de soporte; `nuevo` va antes que
/// `:ticketId` para que no se lea como un identificador.
final List<RouteBase> rutasSoporte = [
  GoRoute(
    path: '/soporte/ayuda',
    name: 'soporte.ayuda',
    builder: (context, state) => const PantallaCentroDeAyuda(),
  ),
  GoRoute(
    path: '/soporte/tickets',
    name: 'soporte.tickets',
    builder: (context, state) => const PantallaMisTickets(),
  ),
  GoRoute(
    path: '/soporte/tickets/nuevo',
    name: 'soporte.ticketNuevo',
    builder: (context, state) => PantallaNuevoTicket(
      referencia: ReferenciaDeTicket.deLaUrl(state.uri.queryParameters),
    ),
  ),
  GoRoute(
    path: '/soporte/tickets/nuevo/seguridad',
    name: 'soporte.ticketDeSeguridad',
    // «¿No fuiste vos?» en un aviso. Ruta fija: un aviso no puede traer parámetros.
    builder: (context, state) =>
        const PantallaNuevoTicket(tema: CategoriaDeTicket.seguridad),
  ),
  GoRoute(
    path: '/soporte/tickets/:ticketId',
    name: 'soporte.ticket',
    builder: (context, state) =>
        PantallaTicket(ticketId: state.pathParameters['ticketId']!),
  ),
];
