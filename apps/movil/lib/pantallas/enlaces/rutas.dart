import 'package:go_router/go_router.dart';

import 'pantalla_enlace_corto.dart';

/// Fuera del shell: se llega desde un enlace, con o sin sesión (CU-188).
final rutasEnlaces = <RouteBase>[
  GoRoute(
    path: '/enlace/:via/:codigo',
    builder: (context, state) => PantallaEnlaceCorto(
      enlace: (
        via: state.pathParameters['via']!,
        codigo: state.pathParameters['codigo']!,
      ),
    ),
  ),
];
