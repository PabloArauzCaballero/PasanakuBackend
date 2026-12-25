import 'dart:math' as math;

import 'package:flutter/material.dart';

/// Confeti determinista: las mismas piezas en cada corrida (sin `Random` sin semilla),
/// así una captura o una prueba siempre ven lo mismo. Sale del centro hacia arriba y se
/// desvanece antes de caer.
class PintorDeConfeti extends CustomPainter {
  const PintorDeConfeti({
    required this.progreso,
    required this.colores,
    this.piezas = cantidad,
  });

  static const int cantidad = 18;

  /// 0 → 1 sobre la duración del confeti.
  final double progreso;
  final List<Color> colores;
  final int piezas;

  @override
  void paint(Canvas canvas, Size size) {
    if (progreso <= 0 || progreso >= 1 || colores.isEmpty) return;
    final centro = size.center(Offset.zero);
    final alcance = size.shortestSide * 0.9;
    for (var i = 0; i < piezas; i += 1) {
      // Reparto parejo de ángulos con un desfase fijo por pieza.
      final angulo = -math.pi / 2 + (i / piezas - 0.5) * math.pi * 1.6;
      final velocidad = 0.55 + 0.45 * ((i * 37) % 10) / 10;
      final salida = Curves.easeOutCubic.transform(progreso);
      final gravedad = progreso * progreso * alcance * 0.25;
      final pos =
          centro +
          Offset(
            math.cos(angulo) * alcance * velocidad * salida,
            math.sin(angulo) * alcance * velocidad * salida + gravedad,
          );
      final opacidad = (1 - Curves.easeIn.transform(progreso)).clamp(0.0, 1.0);
      canvas
        ..save()
        ..translate(pos.dx, pos.dy)
        ..rotate(progreso * math.pi * (i.isEven ? 2 : -2))
        ..drawRect(
          const Rect.fromLTWH(-3, -1.5, 6, 3),
          Paint()
            ..color = colores[i % colores.length].withValues(alpha: opacidad),
        )
        ..restore();
    }
  }

  @override
  bool shouldRepaint(PintorDeConfeti anterior) =>
      progreso != anterior.progreso || colores != anterior.colores;
}
