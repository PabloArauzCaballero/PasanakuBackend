import 'package:flutter/material.dart';

import '../tokens/tokens.dart';

/// El dibujo que preside un vacío, un error o un éxito: el ícono grande en dos discos del
/// mismo tono. Quieto y sin información propia: el título de abajo dice lo que pasó.
class DiscoDeEstado extends StatelessWidget {
  const DiscoDeEstado({
    super.key,
    required this.icono,
    required this.fondo,
    required this.tinta,
    this.chico = false,
  });

  final IconData icono;
  final Color fondo;
  final Color tinta;

  /// Donde el alto es justo, lo decide quien reparte el lugar (`MarcoDeEstado`).
  final bool chico;

  /// Con la letra agrandada el dibujo vuelve a su tamaño chico, sin anillo: en 360 dp empujaba
  /// la acción fuera de la pantalla, y la acción importa más que el dibujo.
  static const double _escalaCompacta = 1.15;

  @override
  Widget build(BuildContext context) {
    final compacto =
        chico || MediaQuery.textScalerOf(context).scale(1) > _escalaCompacta;
    final adentro = compacto
        ? Tactil.minimo + Espacio.s5
        : Espacio.s7 + Espacio.s6;
    final disco = Container(
      width: adentro,
      height: adentro,
      decoration: BoxDecoration(
        color: fondo,
        shape: BoxShape.circle,
        border: Border.all(
          color: tinta.withValues(alpha: 0.35),
          width: Borde.fino,
        ),
      ),
      child: Icon(icono, size: adentro / 2, color: tinta),
    );
    return ExcludeSemantics(
      child: compacto
          ? disco
          : Container(
              padding: const EdgeInsets.all(Espacio.s2),
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                border: Border.all(
                  color: tinta.withValues(alpha: 0.2),
                  width: Borde.fino,
                ),
              ),
              child: disco,
            ),
    );
  }
}
