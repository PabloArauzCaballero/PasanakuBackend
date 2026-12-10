import 'package:flutter/material.dart';

import '../tokens/tokens.dart';

/// Desvanece el borde inferior de una zona desplazable que termina contra un pie fijo
/// (botones de acción). Sin esto, el contenido se corta de golpe detrás del pie y parece
/// que el botón lo pisa: el desvanecido dice «hay más abajo» y deja el corte limpio.
///
/// Solo pinta máscara: no cambia el tamaño ni la posición del hijo, no anima y no
/// depende del tema (la máscara es alfa), así que vale igual en claro y oscuro.
class DesvanecidoInferior extends StatelessWidget {
  const DesvanecidoInferior({
    super.key,
    required this.child,
    this.alto = Espacio.s6,
  });

  final Widget child;

  /// Alto de la franja que se desvanece, medido desde el borde inferior.
  final double alto;

  @override
  Widget build(BuildContext context) {
    // Máscara de transparencia: solo importa el alfa, no es un color de diseño. Opaco = alfa 1.
    final opaco = Colors.transparent.withValues(alpha: 1);
    return ShaderMask(
      blendMode: BlendMode.dstIn,
      shaderCallback: (caja) {
        final fraccion = caja.height <= 0
            ? 0.0
            : (alto / caja.height).clamp(0.0, 1.0);
        return LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [opaco, opaco, Colors.transparent],
          stops: [0, 1 - fraccion, 1],
        ).createShader(caja);
      },
      child: child,
    );
  }
}
