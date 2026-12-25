import 'dart:ui' show ImageFilter;

import 'package:flutter/material.dart';

import '../atomos/hundido_al_tocar.dart';
import '../tokens/tokens.dart';

/// Cuánto se despega una tarjeta de la pantalla (H4.S2.M1).
enum NivelDeTarjeta {
  /// Sin sombra: dentro de otra superficie o en listas densas.
  plana,

  /// La de siempre: borde fino y sombra de dos capas.
  elevada,

  /// Degradado de marca con sombra propia: la cifra que manda (saldo, pozo).
  heroe,

  /// Vidrio esmerilado: solo sobre contenido que se ve por detrás.
  vidrio,
}

/// Superficie base de toda tarjeta: radio, borde y sombra de los tokens, según su `nivel`.
class Tarjeta extends StatelessWidget {
  const Tarjeta({
    super.key,
    required this.child,
    this.relleno = true,
    this.onTap,
    this.etiqueta,
    this.nivel = NivelDeTarjeta.elevada,
  });
  final Widget child;
  final bool relleno;
  final VoidCallback? onTap;
  final String? etiqueta;
  final NivelDeTarjeta nivel;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final radio = BorderRadius.circular(Radios.lg);
    final decoracion = switch (nivel) {
      NivelDeTarjeta.plana => BoxDecoration(
        color: t.surface,
        borderRadius: radio,
        border: Border.all(color: t.border, width: Borde.fino),
      ),
      NivelDeTarjeta.elevada => BoxDecoration(
        color: t.surface,
        borderRadius: radio,
        border: Border.all(color: t.border, width: Borde.fino),
        boxShadow: Elevacion.tarjeta(t),
      ),
      NivelDeTarjeta.heroe => BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [t.heroInicio, t.heroFin],
        ),
        borderRadius: radio,
        boxShadow: Elevacion.heroe(t),
      ),
      NivelDeTarjeta.vidrio => BoxDecoration(
        color: t.vidrio,
        borderRadius: radio,
        border: Border.all(color: t.vidrioBorde, width: Borde.fino),
      ),
    };
    Widget contenido = Container(
      width: double.infinity,
      padding: relleno ? const EdgeInsets.all(Espacio.s4) : EdgeInsets.zero,
      decoration: decoracion,
      child: nivel == NivelDeTarjeta.heroe
          ? DefaultTextStyle.merge(
              style: TextStyle(color: t.heroTexto),
              child: child,
            )
          : child,
    );
    if (nivel == NivelDeTarjeta.vidrio) {
      contenido = ClipRRect(
        borderRadius: radio,
        child: BackdropFilter(
          filter: ImageFilter.blur(sigmaX: Espacio.s3, sigmaY: Espacio.s3),
          child: contenido,
        ),
      );
    }
    final cuerpo = contenido;
    if (onTap == null) return cuerpo;
    return HundidoAlTocar(
      child: Semantics(
        button: true,
        label: etiqueta,
        child: InkWell(
          onTap: onTap,
          borderRadius: BorderRadius.circular(Radios.lg),
          child: cuerpo,
        ),
      ),
    );
  }
}
