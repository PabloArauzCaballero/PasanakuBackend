import 'package:flutter/material.dart';

import '../atomos/movimiento.dart';
import '../tokens/tokens.dart';
import 'pintor_de_confeti.dart';

/// Confirmación sobria: marca que crece y tilde que se dibuja.
///
/// Con `confeti` suma un chorro breve (≤ 900 ms, `Movimiento.confetiDeAporte`) que
/// **solo corresponde a un éxito de dinero ya confirmado** (un aporte acreditado por
/// la pasarela, regla 91.3), nunca a «enviado» ni a «procesando». Con «reducir
/// movimiento» no hay confeti ni crecimiento: queda la marca con el tilde entero.
class CelebracionDeExito extends StatefulWidget {
  const CelebracionDeExito({
    super.key,
    this.onCompleto,
    this.etiqueta = 'Cuenta creada',
    this.confeti = false,
  });

  /// Se llama una sola vez cuando termina. Sin él, la marca se queda en pantalla.
  final VoidCallback? onCompleto;

  /// Lo que anuncia el lector de pantalla («Aporte confirmado»).
  final String etiqueta;

  /// Chorro de confeti; solo para un éxito de dinero confirmado.
  final bool confeti;

  @override
  State<CelebracionDeExito> createState() => _CelebracionDeExitoState();
}

class _CelebracionDeExitoState extends State<CelebracionDeExito>
    with TickerProviderStateMixin {
  var _iniciada = false;
  var _notificada = false;
  late final AnimationController _control = AnimationController(
    vsync: this,
    duration: Movimiento.celebracionDeAlta,
  )..addStatusListener(_alCompletar);
  late final AnimationController _chorro = AnimationController(
    vsync: this,
    duration: Movimiento.confetiDeAporte,
  );
  late final Animation<double> _escala = CurvedAnimation(
    parent: _control,
    curve: Curves.easeOutBack,
  );
  late final Animation<double> _trazo = CurvedAnimation(
    parent: _control,
    curve: const Interval(0.28, 1, curve: Movimiento.llega),
  );

  void _alCompletar(AnimationStatus estado) {
    if (estado != AnimationStatus.completed || _notificada) return;
    _notificada = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) widget.onCompleto?.call();
    });
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_iniciada) return;
    _iniciada = true;
    if (reducirMovimiento(context)) {
      _control.value = 1;
    } else {
      _control.forward();
      if (widget.confeti) _chorro.forward();
    }
  }

  @override
  void dispose() {
    _control.dispose();
    _chorro.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final confeti = widget.confeti
        ? ExcludeSemantics(
            child: IgnorePointer(
              child: RepaintBoundary(
                child: AnimatedBuilder(
                  animation: _chorro,
                  builder: (context, _) => CustomPaint(
                    size: const Size.square(240),
                    painter: PintorDeConfeti(
                      progreso: _chorro.value,
                      colores: [t.brand, t.accent, t.info, t.ok],
                    ),
                  ),
                ),
              ),
            ),
          )
        : null;
    return Semantics(
      liveRegion: true,
      label: widget.etiqueta,
      child: Center(
        child: Stack(
          alignment: Alignment.center,
          clipBehavior: Clip.none,
          children: [
            ?confeti,
            AnimatedBuilder(
              animation: _control,
              builder: (context, _) => Transform.scale(
                scale: _escala.value.clamp(0.0, 1.12),
                child: Container(
                  width: 96,
                  height: 96,
                  alignment: Alignment.center,
                  decoration: BoxDecoration(
                    color: t.brand,
                    shape: BoxShape.circle,
                  ),
                  child: CustomPaint(
                    size: const Size(48, 48),
                    // Texto sobre verde sólido, no `brandTexto`: ese vale lo mismo que el relleno
                    // `brand` y el tilde quedaba verde sobre verde, invisible, en los dos temas.
                    painter: _TildeDeExito(_trazo.value, t.sobreVerdeSolido),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _TildeDeExito extends CustomPainter {
  const _TildeDeExito(this.progreso, this.color);

  final double progreso;
  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    final trazo = Path()
      ..moveTo(size.width * 0.16, size.height * 0.53)
      ..lineTo(size.width * 0.41, size.height * 0.77)
      ..lineTo(size.width * 0.86, size.height * 0.25);
    final medida = trazo.computeMetrics().first;
    final visible = medida.extractPath(0, medida.length * progreso);
    canvas.drawPath(
      visible,
      Paint()
        ..color = color
        ..style = PaintingStyle.stroke
        ..strokeWidth = 5
        ..strokeCap = StrokeCap.round
        ..strokeJoin = StrokeJoin.round,
    );
  }

  @override
  bool shouldRepaint(_TildeDeExito oldDelegate) =>
      progreso != oldDelegate.progreso || color != oldDelegate.color;
}
