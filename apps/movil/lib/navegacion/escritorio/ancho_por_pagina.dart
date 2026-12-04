import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'corte.dart';

/// Cada página de escritorio lleva su propio ancho máximo (R-D-05). Antes lo fijaba el
/// shell para el navegador entero según la ruta de arriba, y al apilar o desapilar una
/// pantalla la de abajo cambiaba de ancho a la vista. Ahora el ancho viaja con la
/// transición de cada ruta: la de abajo conserva el suyo.
///
/// Se engancha reemplazando el `pageTransitionsTheme` del tema solo en escritorio
/// ([conAnchoPorPagina]): la transición de fábrica del sistema de diseño sigue igual,
/// esto solo envuelve a la página. La página cubre toda el área con el fondo, así que
/// durante una transición no se ve la de abajo por los costados.
ThemeData conAnchoPorPagina(ThemeData tema) {
  final base = tema.pageTransitionsTheme.builders;
  return tema.copyWith(
    pageTransitionsTheme: PageTransitionsTheme(
      builders: {
        for (final p in TargetPlatform.values)
          p: _ConAncho(base[p] ?? const ZoomPageTransitionsBuilder()),
      },
    ),
  );
}

/// El ancho máximo de una página según su ruta (`RouteSettings` de go_router: el nombre
/// de la ruta y, en `arguments`, sus parámetros). `null` = sin tope: la página del shell
/// (sin nombre) ocupa todo y cada pestaña adentro pone el suyo.
double? anchoParaPagina(RouteSettings ajustes) {
  final nombre = ajustes.name;
  if (nombre == null || nombre.isEmpty) return null;
  final argumentos = ajustes.arguments;
  final conParticipante =
      argumentos is Map && argumentos.containsKey('participante');
  final amplia = switch (nombre) {
    'billetera.inicio' || 'pasanaku.grupo' => true,
    // Sin participante es la lista de mis grupos; con él, el estado de uno.
    'pasanaku.miEstado' => !conParticipante,
    _ => false,
  };
  return amplia ? anchoAmplio : anchoDeLectura;
}

class _ConAncho extends PageTransitionsBuilder {
  const _ConAncho(this.base);
  final PageTransitionsBuilder base;

  @override
  Widget buildTransitions<T>(
    PageRoute<T> route,
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
    Widget child,
  ) {
    final ancho = anchoParaPagina(route.settings);
    final hijo = ancho == null
        ? child
        : ColoredBox(
            color: Tokens.of(context).bg,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(
                Espacio.s4,
                Espacio.s4,
                Espacio.s4,
                0,
              ),
              child: Align(
                alignment: Alignment.topCenter,
                child: ConstrainedBox(
                  constraints: BoxConstraints(maxWidth: ancho),
                  child: child,
                ),
              ),
            ),
          );
    return base.buildTransitions(
      route,
      context,
      animation,
      secondaryAnimation,
      hijo,
    );
  }
}
