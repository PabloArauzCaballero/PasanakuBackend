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
  });

  final IconData icono;
  final Color fondo;
  final Color tinta;

  static const double tamano = Espacio.s7 * 2 + Espacio.s4;

  @override
  Widget build(BuildContext context) => ExcludeSemantics(
    child: Container(
      width: tamano,
      height: tamano,
      alignment: Alignment.center,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        border: Border.all(
          color: tinta.withValues(alpha: 0.2),
          width: Borde.fino,
        ),
      ),
      child: Container(
        width: tamano - Espacio.s5,
        height: tamano - Espacio.s5,
        decoration: BoxDecoration(
          color: fondo,
          shape: BoxShape.circle,
          border: Border.all(
            color: tinta.withValues(alpha: 0.35),
            width: Borde.fino,
          ),
        ),
        child: Icon(icono, size: Espacio.s7 - Espacio.s1, color: tinta),
      ),
    ),
  );
}
