import 'package:go_router/go_router.dart';

/// ¿Lo que está a la vista es una pantalla del shell (las pestañas)? Solo esas tienen
/// versión de escritorio en este build (D2 del plan maestro); el resto —portada, alta,
/// invitación, avisos— sigue dentro del marco de teléfono en la web.
///
/// En go_router, una ruta de arriba apilada con `push` sobre el shell queda como último
/// elemento suelto de la lista; una apilada dentro de una rama queda adentro del
/// `ShellRouteMatch` (`RouteMatchList.push`, go_router 17.5.0 `match.dart:607`). Por eso
/// alcanza con mirar el último elemento de primer nivel.
bool shellALaVista(GoRouter enrutador) {
  final coincidencias = enrutador.routerDelegate.currentConfiguration.matches;
  return coincidencias.isNotEmpty && coincidencias.last is ShellRouteMatch;
}
