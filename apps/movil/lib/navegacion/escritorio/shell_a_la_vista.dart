import 'package:go_router/go_router.dart';

import '../acceso_a_rutas.dart';

/// ¿Lo que está a la vista es una pantalla del shell (las pestañas)?
///
/// En go_router, una ruta de arriba apilada con `push` sobre el shell queda como último
/// elemento suelto de la lista; una apilada dentro de una rama queda adentro del
/// `ShellRouteMatch` (`RouteMatchList.push`, go_router 17.5.0 `match.dart:607`). Por eso
/// alcanza con mirar el último elemento de primer nivel.
bool shellALaVista(GoRouter enrutador) {
  final coincidencias = enrutador.routerDelegate.currentConfiguration.matches;
  return coincidencias.isNotEmpty && coincidencias.last is ShellRouteMatch;
}

/// Rutas de arriba (fuera del shell) que en escritorio siguen con el menú y su columna,
/// en vez de volver al marco de teléfono (R-D-06): se abren desde el ciclo central —la
/// campana, la tienda de aliados— y exigen sesión. Portada, alta e invitación quedan en
/// el marco: se ven sin sesión y el menú ofrecería destinos a los que no se puede ir.
const _deArribaConEscritorio = ['/notificaciones/', '/alianzas/'];

/// ¿Lo que está a la vista tiene versión de escritorio? El shell, o una de las rutas de
/// arriba que la tienen.
bool rutaConEscritorio(GoRouter enrutador) {
  final coincidencias = enrutador.routerDelegate.currentConfiguration.matches;
  if (coincidencias.isEmpty) return false;
  final ultima = coincidencias.last;
  if (ultima is ShellRouteMatch) return true;
  // La ubicación de la ruta a la vista (también si se apiló con `push`: la `uri` de la
  // lista sigue siendo la de abajo).
  final camino = Uri.parse(ultima.matchedLocation).path;
  return camino == rutaDeIdentidadRequerida ||
      _deArribaConEscritorio.any(camino.startsWith);
}
