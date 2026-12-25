import 'package:flutter/material.dart';

import '../atomos/pintor_de_aura.dart';
import '../tokens/tokens.dart';

/// Pone [hijo] sobre el aura de marca, que es el fondo de las pantallas de entrada.
///
/// El aura va **detrás y sin tocar el toque**: es `IgnorePointer` y `ExcludeSemantics`,
/// así que ni recibe dedos ni le aparece a quien navega con lector de pantalla.
///
/// Las intensidades son bajas a propósito —ninguna luz llega al 10 %—: se tiene que
/// notar que el fondo no es un papel liso, sin que nadie pueda decir qué vio. En
/// oscuro se suben, porque sobre un fondo oscuro la misma transparencia se pierde, y
/// el viñeteo se hace más profundo, que es como se ve la luz de verdad en un cuarto
/// oscuro.
class FondoDeMarca extends StatelessWidget {
  const FondoDeMarca({super.key, required this.hijo, this.intensidad = 1})
    : assert(
        intensidad >= 0 && intensidad <= 1,
        'La intensidad es una fracción de 0 a 1',
      );

  /// El fondo de una pantalla raíz (Inicio, Grupos, Mi estado, Perfil): las mismas luces,
  /// a [intensidadRaiz] de su fuerza. Ahí hay cifras y filas que leer; el halo tiene que
  /// distinguirse del papel liso sin competir con el saldo.
  const FondoDeMarca.raiz({super.key, required this.hijo})
    : intensidad = intensidadRaiz;

  /// Fuerza del halo en pantallas raíz, como fracción de la de entrada.
  static const intensidadRaiz = 0.5;

  final Widget hijo;

  /// Cuánto de la luz de entrada se pinta: 1 es la de portada y 0 la apaga del todo.
  final double intensidad;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final oscuro = Theme.of(context).brightness == Brightness.dark;
    double a(double base) => base * intensidad;
    return ColoredBox(
      color: t.bg,
      child: Stack(
        fit: StackFit.expand,
        children: [
          IgnorePointer(
            child: ExcludeSemantics(
              child: CustomPaint(
                painter: PintorDeAura(
                  luz: t.surface.withValues(alpha: oscuro ? a(0.10) : a(0.85)),
                  halo: t.surface.withValues(alpha: oscuro ? a(0.18) : a(0.09)),
                  brillo: t.accent.withValues(
                    alpha: oscuro ? a(0.14) : a(0.08),
                  ),
                  linea: t.surface.withValues(
                    alpha: oscuro ? a(0.10) : a(0.06),
                  ),
                  vineta: Paleta.ink.withValues(
                    alpha: oscuro ? a(0.30) : a(0.06),
                  ),
                ),
              ),
            ),
          ),
          hijo,
        ],
      ),
    );
  }
}
