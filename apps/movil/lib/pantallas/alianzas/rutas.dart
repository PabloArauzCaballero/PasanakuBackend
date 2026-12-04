import 'package:go_router/go_router.dart';

import 'pantalla_tienda.dart';

/// La casa de la pestaña «Tienda» (CORR-C, D1-b).
const rutaDeLaTienda = '/alianzas/tienda';

/// Las rutas del dominio alianzas. Desde CORR-C son una rama del shell (pestaña «Tienda»):
/// el enchufe de `navegacion/rutas.dart` las monta ahí, y llenarlas no toca el shell.
final List<RouteBase> rutasAlianzas = [
  GoRoute(
    path: rutaDeLaTienda,
    name: 'alianzas.tienda',
    builder: (context, state) => const PantallaTienda(),
  ),
];
