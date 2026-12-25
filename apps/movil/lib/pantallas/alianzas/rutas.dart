import 'package:go_router/go_router.dart';

import 'pantalla_guardados.dart';
import 'pantalla_mi_compra.dart';
import 'pantalla_mis_compras.dart';
import 'pantalla_publicacion.dart';
import 'pantalla_socio.dart';
import 'pantalla_tienda.dart';
import 'rutas_de_la_tienda.dart';

export 'rutas_de_la_tienda.dart';

/// Las rutas del dominio alianzas. Desde CORR-C son una rama del shell (pestaña «Tienda»):
/// el enchufe de `navegacion/rutas.dart` las monta ahí, y llenarlas no toca el shell.
///
/// «Mis compras», los guardados y la página del socio van ANTES de `:publicacionId`:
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
        routes: [
          GoRoute(
            path: ':compraId',
            name: 'alianzas.mi-compra',
            builder: (context, state) =>
                PantallaMiCompra(compraId: state.pathParameters['compraId']!),
          ),
        ],
      ),
      GoRoute(
        path: 'guardados',
        name: 'alianzas.guardados',
        builder: (context, state) => const PantallaGuardados(),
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
