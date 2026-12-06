import 'package:go_router/go_router.dart';

import 'pantalla_mis_compras.dart';
import 'pantalla_publicacion.dart';
import 'pantalla_socio.dart';
import 'pantalla_tienda.dart';
import 'rutas_de_la_tienda.dart';

export 'rutas_de_la_tienda.dart';

/// Las rutas del dominio alianzas. Desde CORR-C son una rama del shell (pestaña «Tienda»):
/// el enchufe de `navegacion/rutas.dart` las monta ahí, y llenarlas no toca el shell.
///
/// «Mis compras» y la página del socio (Ola 1, CU-140/141) van ANTES de `:publicacionId`:
/// si no, `mis-compras` se leería como el id de una oferta.
final List<RouteBase> rutasAlianzas = [
  GoRoute(
    path: rutaDeLaTienda,
    name: 'alianzas.tienda',
    builder: (context, state) => const PantallaTienda(),
    routes: [
      GoRoute(
        path: 'mis-compras',
        name: 'alianzas.mis-compras',
        builder: (context, state) => const PantallaMisCompras(),
      ),
      GoRoute(
        path: 'socios/:socioId',
        name: 'alianzas.socio',
        builder: (context, state) =>
            PantallaSocio(socioId: state.pathParameters['socioId']!),
      ),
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
