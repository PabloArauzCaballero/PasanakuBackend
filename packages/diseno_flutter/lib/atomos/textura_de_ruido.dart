import 'dart:math' as math;
import 'dart:ui' show PointMode;

import 'package:flutter/material.dart';

/// Grano fino sobre una superficie de color (la tarjeta héroe, ADR-053, H4.S2.M2).
///
/// Un degradado liso se ve «de pantalla»; con grano parece material. Es **decoración**:
/// no lleva información, no se anima y la semántica lo ignora. Los puntos salen de una
/// semilla fija, así que la captura es la misma en cada corrida.
class TexturaDeRuido extends StatelessWidget {
  const TexturaDeRuido({
    super.key,
    required this.color,
    this.puntos = 1800,
    this.opacidad = 0.12,
  });

  /// Color de los granos (en la tarjeta héroe, el del texto sobre ella).
  final Color color;
  final int puntos;
  final double opacidad;

  @override
  Widget build(BuildContext context) => ExcludeSemantics(
    child: IgnorePointer(
      child: CustomPaint(
        painter: PintorDeRuido(
          color: color,
          puntos: puntos,
          opacidad: opacidad,
        ),
        size: Size.infinite,
      ),
    ),
  );
}

/// Pinta [puntos] granos repartidos con una semilla fija.
class PintorDeRuido extends CustomPainter {
  PintorDeRuido({
    required this.color,
    required this.puntos,
    required this.opacidad,
  });

  final Color color;
  final int puntos;
  final double opacidad;

  static const _semilla = 53;

  /// Los granos en coordenadas de 0 a 1: se calculan una vez por cantidad.
  static final _cache = <int, List<Offset>>{};

  static List<Offset> unitarios(int cantidad) =>
      _cache.putIfAbsent(cantidad, () {
        final azar = math.Random(_semilla);
        return [
          for (var i = 0; i < cantidad; i++)
            Offset(azar.nextDouble(), azar.nextDouble()),
        ];
      });

  @override
  void paint(Canvas canvas, Size size) {
    final pintura = Paint()
      ..color = color.withValues(alpha: opacidad)
      ..strokeWidth = 1
      ..strokeCap = StrokeCap.round;
    canvas.drawPoints(PointMode.points, [
      for (final u in unitarios(puntos))
        Offset(u.dx * size.width, u.dy * size.height),
    ], pintura);
  }

  @override
  bool shouldRepaint(PintorDeRuido anterior) =>
      anterior.color != color ||
      anterior.puntos != puntos ||
      anterior.opacidad != opacidad;
}
