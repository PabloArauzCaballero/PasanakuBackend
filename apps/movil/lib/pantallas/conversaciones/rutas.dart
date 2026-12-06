import 'package:go_router/go_router.dart';

import 'composicion_del_hilo.dart';
import 'contenido/contenido_del_mensaje.dart';
import 'pantalla_de_conversacion.dart';
import 'pantalla_de_mensajes.dart';
import 'pantalla_de_preferencias.dart';
import 'pantalla_de_ubicacion.dart';
import 'presentacion/hoja_de_denuncia.dart';

/// Las rutas del chat del cliente (MKT Ola 3 · L3). Se navegan por encima del
/// shell, con `push`, como `notificaciones`.
final List<RouteBase> rutasConversaciones = [
  GoRoute(
    path: '/conversaciones',
    name: 'conversaciones.lista',
    builder: (context, state) => const PantallaDeMensajes(),
  ),
  GoRoute(
    path: '/conversaciones/:id',
    name: 'conversaciones.hilo',
    builder: (context, state) {
      final id = state.pathParameters['id']!;
      return PantallaDeConversacion(
        conversacionId: id,
        composicion: ComposicionDelHilo(
          conversacionId: id,
          alPedirUbicacion: () => context.push(
            '/conversaciones/${Uri.encodeComponent(id)}/ubicacion',
          ),
        ),
        contenido: contenidoDelMensaje,
        alDenunciar: (m) => denunciar(context, m),
      );
    },
  ),
  GoRoute(
    path: '/conversaciones/:id/ubicacion',
    name: 'conversaciones.ubicacion',
    builder: (context, state) =>
        PantallaDeUbicacion(conversacionId: state.pathParameters['id']!),
  ),
  GoRoute(
    path: '/conversaciones/:id/ajustes',
    name: 'conversaciones.ajustes',
    builder: (context, state) =>
        PantallaDePreferencias(conversacionId: state.pathParameters['id']!),
  ),
];
