import 'package:flutter/material.dart';

import 'movimiento.dart';

/// Un brillo suave que sigue al dedo sobre una superficie (la tarjeta héroe, ADR-053,
/// H4.S2.M2): le contesta a la persona «sí, es un objeto y me siento tocándolo».
///
/// No intercepta toques (usa un [Listener]) ni cambia la semántica: los botones de
/// adentro siguen funcionando igual. El brillo se enciende y se apaga en
/// [Movimiento.micro] y **no existe** con «reducir movimiento»: es decoración que sigue
/// al gesto, y quien pidió quietud no lo necesita para entender nada.
class BrilloAlTocar extends StatefulWidget {
  const BrilloAlTocar({
    super.key,
    required this.color,
    required this.radio,
    required this.hijo,
    this.opacidad = 0.3,
  });

  final Color color;

  /// Alcance del brillo, en dp, desde el punto tocado.
  final double radio;
  final double opacidad;
  final Widget hijo;

  @override
  State<BrilloAlTocar> createState() => _BrilloAlTocarState();
}

class _BrilloAlTocarState extends State<BrilloAlTocar> {
  Offset? _punto;
  bool _encendido = false;

  void _mover(PointerEvent e) => setState(() {
    _punto = e.localPosition;
    _encendido = true;
  });

  void _soltar(PointerEvent _) => setState(() => _encendido = false);

  @override
  Widget build(BuildContext context) {
    if (reducirMovimiento(context)) return widget.hijo;
    return Listener(
      behavior: HitTestBehavior.translucent,
      onPointerDown: _mover,
      onPointerMove: _mover,
      onPointerUp: _soltar,
      onPointerCancel: _soltar,
      child: Stack(
        children: [
          widget.hijo,
          if (_punto != null)
            Positioned.fill(
              child: IgnorePointer(
                child: ExcludeSemantics(
                  child: AnimatedOpacity(
                    opacity: _encendido ? 1 : 0,
                    duration: Movimiento.micro,
                    child: CustomPaint(
                      key: const ValueKey('brillo-al-tocar'),
                      painter: _PintorDelBrillo(
                        punto: _punto!,
                        color: widget.color.withValues(alpha: widget.opacidad),
                        radio: widget.radio,
                      ),
                    ),
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

class _PintorDelBrillo extends CustomPainter {
  const _PintorDelBrillo({
    required this.punto,
    required this.color,
    required this.radio,
  });

  final Offset punto;
  final Color color;
  final double radio;

  @override
  void paint(Canvas canvas, Size size) {
    final pintura = Paint()
      ..shader = RadialGradient(
        colors: [color, color.withValues(alpha: 0)],
      ).createShader(Rect.fromCircle(center: punto, radius: radio));
    canvas.drawRect(Offset.zero & size, pintura);
  }

  @override
  bool shouldRepaint(_PintorDelBrillo anterior) =>
      anterior.punto != punto ||
      anterior.color != color ||
      anterior.radio != radio;
}
