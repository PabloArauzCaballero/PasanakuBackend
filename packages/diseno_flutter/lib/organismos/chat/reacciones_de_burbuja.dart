import 'package:flutter/material.dart';

import '../../tokens/tokens.dart';

/// Una reacción ya puesta: el emoji, su nombre para el lector, cuántas y si una es mía.
class ReaccionVisible {
  const ReaccionVisible({
    required this.emoji,
    required this.nombre,
    required this.cantidad,
    this.mia = false,
  });
  final String emoji;
  final String nombre;
  final int cantidad;
  final bool mia;
}

/// Las reacciones debajo de una burbuja. Cada una se anuncia con nombre y cantidad
/// («Me gusta, 2, incluida la tuya»), nunca solo con el emoji.
class ReaccionesDeBurbuja extends StatelessWidget {
  const ReaccionesDeBurbuja({super.key, required this.reacciones});
  final List<ReaccionVisible> reacciones;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final estilo = Theme.of(context).textTheme.labelSmall;
    return Wrap(
      spacing: Espacio.s1,
      runSpacing: Espacio.s1,
      children: [
        for (final r in reacciones)
          Semantics(
            label:
                '${r.nombre}, ${r.cantidad}${r.mia ? ', incluida la tuya' : ''}',
            excludeSemantics: true,
            child: DecoratedBox(
              decoration: BoxDecoration(
                color: r.mia ? t.brandBg : t.surface,
                border: Border.all(color: r.mia ? t.brand : t.border),
                borderRadius: BorderRadius.circular(Radios.pill),
              ),
              child: Padding(
                padding: const EdgeInsets.symmetric(
                  horizontal: Espacio.s2,
                  vertical: Espacio.s1 / 2,
                ),
                child: Text(
                  r.cantidad > 1 ? '${r.emoji} ${r.cantidad}' : r.emoji,
                  style: estilo?.copyWith(color: t.text),
                ),
              ),
            ),
          ),
      ],
    );
  }
}
