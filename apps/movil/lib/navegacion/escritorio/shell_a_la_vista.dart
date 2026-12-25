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

/// Cómo se dibuja en escritorio lo que está a la vista (H7, CORR-D2).
enum ComposicionDeEscritorio {
  /// El marco de teléfono de siempre (la cámara del alta, AD6).
  marco,

  /// El menú lateral fijo y la página con su ancho (shell y rutas de arriba con sesión).
  conMenu,

  /// Columna de entrada centrada, sin menú: se ve sin sesión y el menú ofrecería destinos
  /// a los que no se puede ir (AD5).
  entrada,
}

/// Rutas de arriba (fuera del shell) que en escritorio siguen con el menú y su columna
/// (R-D-06 y CORR-D2): se abren desde el ciclo central —la campana, la tienda, el escáner
/// del menú, la verificación— y exigen sesión.
const _deArribaConMenu = [
  '/notificaciones/',
  '/alianzas/',
  rutaDeIdentidadRequerida,
  rutaDeVerificarIdentidad,
  rutaDeVerificacionDeSesion,
  '/pasanaku/escanear',
  rutaDePagarConQr,
];

/// La cámara del alta: vista y juez de pose pensados en vertical (AD6).
const _conMarco = ['/registro/camara', '/registro/prueba-de-vida'];

/// Lo que se ve antes de tener sesión o durante el alta (AD5, AD8).
const _deEntrada = [
  '/portada',
  '/tour',
  '/ingreso',
  '/registro',
  '/identidad/mfa',
  '/identidad/contrato',
  '/identidad/bienvenida',
  '/pasanaku/unirse/',
];

/// La composición para un camino de arriba (fuera del shell).
ComposicionDeEscritorio composicionDeCamino(String camino) {
  bool en(String r) => r.endsWith('/') ? camino.startsWith(r) : camino == r;
  if (_conMarco.any(en)) return ComposicionDeEscritorio.marco;
  if (_deArribaConMenu.any(en)) return ComposicionDeEscritorio.conMenu;
  final entrada = _deEntrada.any(
    (r) => en(r) || (!r.endsWith('/') && camino.startsWith('$r/')),
  );
  return entrada
      ? ComposicionDeEscritorio.entrada
      : ComposicionDeEscritorio.marco;
}

/// La composición de lo que está a la vista.
ComposicionDeEscritorio composicionDe(GoRouter enrutador) {
  final coincidencias = enrutador.routerDelegate.currentConfiguration.matches;
  if (coincidencias.isEmpty) return ComposicionDeEscritorio.marco;
  final ultima = coincidencias.last;
  if (ultima is ShellRouteMatch) return ComposicionDeEscritorio.conMenu;
  // La ubicación de la ruta a la vista (también si se apiló con `push`: la `uri` de la
  // lista sigue siendo la de abajo).
  return composicionDeCamino(Uri.parse(ultima.matchedLocation).path);
}

/// ¿Lo que está a la vista tiene versión de escritorio? Todo menos el marco.
bool rutaConEscritorio(GoRouter enrutador) =>
    composicionDe(enrutador) != ComposicionDeEscritorio.marco;
