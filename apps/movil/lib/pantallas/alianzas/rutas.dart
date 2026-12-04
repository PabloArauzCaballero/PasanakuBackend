import 'package:go_router/go_router.dart';

import 'pantalla_publicacion.dart';
import 'pantalla_tienda.dart';
import 'rutas_de_la_tienda.dart';

export 'rutas_de_la_tienda.dart';

/// Las rutas del dominio alianzas. Desde CORR-C son una rama del shell (pestaña «Tienda»):
/// el enchufe de `navegacion/rutas.dart` las monta ahí, y llenarlas no toca el shell.
final List<RouteBase> rutasAlianzas = [
  GoRoute(
    path: rutaDeLaTienda,
    name: 'alianzas.tienda',
    builder: (context, state) => const PantallaTienda(),
    routes: [
      GoRoute(
        path: ':publicacionId',
        name: 'alianzas.publicacion',
        builder: (context, state) => PantallaPublicacion(
          publicacionId: state.pathParameters['publicacionId']!,
        ),
      ),
    ],
  ),
];
