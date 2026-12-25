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
    // Solo cuenta el alfa de la máscara: cualquier token opaco sirve, y así no hay literal de color.
    final opaco = Tokens.of(context).text;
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

/// [DesvanecidoInferior] solo mientras quede contenido por ver. Lo que falta desplazar que es
/// puro [aire] del final no cuenta: si no, el último renglón quedaba tapado sin haber nada más.
class DesvanecidoSiHayMas extends StatefulWidget {
  const DesvanecidoSiHayMas({
    super.key,
    required this.child,
    required this.alto,
    this.aire = 0,
  });

  final Widget child;
  final double alto;
  final double aire;

  @override
  State<DesvanecidoSiHayMas> createState() => _DesvanecidoSiHayMasState();
}

class _DesvanecidoSiHayMasState extends State<DesvanecidoSiHayMas> {
  double _falta = 0;

  bool _medir(ScrollMetrics m, int profundidad) {
    if (profundidad == 0 && m.axis == Axis.vertical) {
      final falta = (m.extentAfter - widget.aire).clamp(0.0, widget.alto);
      if (falta != _falta) setState(() => _falta = falta);
    }
    return false;
  }

  @override
  Widget build(BuildContext context) =>
      NotificationListener<ScrollMetricsNotification>(
        onNotification: (n) => _medir(n.metrics, n.depth),
        child: NotificationListener<ScrollUpdateNotification>(
          onNotification: (n) => _medir(n.metrics, n.depth),
          child: DesvanecidoInferior(alto: _falta, child: widget.child),
        ),
      );
}
