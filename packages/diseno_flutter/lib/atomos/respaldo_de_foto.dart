import 'dart:math';

import 'package:flutter/material.dart';

import '../tokens/tokens.dart';
import 'tinte.dart';

/// Lo que se ve donde iría una foto que no hay o no se pudo bajar: el ícono de lo que es, en
/// un disco sobre su tono suave, con contorno. Llena el lugar que le dan (no empuja nada) y
/// no se hace pasar por una foto.
///
/// Es adorno para el lector de pantalla: quien lo usa ya dice qué producto es.
class RespaldoDeFoto extends StatelessWidget {
  const RespaldoDeFoto({
    super.key,
    required this.icono,
    this.radio = Radios.md,
    this.tinte = Tinte.marca,
  });

  final IconData icono;
  final double radio;
  final Tinte tinte;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final (fondo, tinta) = tinte.coloresDe(t);
    return ExcludeSemantics(
      child: DecoratedBox(
        decoration: BoxDecoration(
          color: fondo,
          borderRadius: BorderRadius.circular(radio),
          border: Border.all(
            color: tinta.withValues(alpha: 0.35),
            width: Borde.fino,
          ),
        ),
        child: LayoutBuilder(
          builder: (context, limites) {
            // El disco crece con el lugar, con tope: en la ficha no es un cartel.
            final disco = min(limites.biggest.shortestSide / 2, Espacio.s7 * 2);
            return Center(
              child: Container(
                width: disco,
                height: disco,
                decoration: BoxDecoration(
                  color: t.surface,
                  shape: BoxShape.circle,
                ),
                child: Icon(icono, size: disco / 2, color: tinta),
              ),
            );
          },
        ),
      ),
    );
  }
}
