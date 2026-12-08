import 'package:flutter/cupertino.dart'
    show CupertinoSliverRefreshControl, RefreshIndicatorMode;
import 'package:flutter/material.dart';

import '../atomos/marca.dart';
import '../atomos/movimiento.dart';
import '../tokens/tokens.dart';

/// Cuánto del trazo de la marca está dibujado según lo que la persona tiró, de 0 a 1.
/// Puro y sin estado: lo prueba `refresco_de_marca_test.dart` sin montar nada.
double avanceDeTiron(double tirado, double umbral) {
  if (umbral <= 0 || tirado.isNaN) return 0;
  return (tirado / umbral).clamp(0.0, 1.0);
}

/// **Arrastrar para refrescar con la marca** (H5.S2.M6). Va como primer sliver de un
/// `CustomScrollView` con `physics: AlwaysScrollableScrollPhysics(parent: BouncingScrollPhysics())`.
///
/// - Mientras la persona tira, la marca se **dibuja** al ritmo del dedo: es la respuesta
///   «me hizo caso» de `apple-design`, sin texto ni número.
/// - Al soltar pasado el umbral, la marca **gira** mientras `alRefrescar` no termine.
/// - Con «reducir movimiento» no gira: queda la marca completa, quieta, con la etiqueta
///   «Actualizando» para el lector.
/// - El futuro de `alRefrescar` decide cuándo se cierra: un error no deja la marca girando.
class RefrescoDeMarca extends StatelessWidget {
  const RefrescoDeMarca({
    super.key,
    required this.alRefrescar,
    this.umbral = 80,
    this.tamano = 32,
  });

  final Future<void> Function() alRefrescar;

  /// Lo que hay que tirar, en píxeles lógicos, para que el refresco se dispare.
  final double umbral;
  final double tamano;

  /// Si `alRefrescar` falla, el indicador se cierra igual y el error se reporta al
  /// manejador del framework: ni queda girando para siempre ni se traga en silencio.
  Future<void> _protegido() async {
    try {
      await alRefrescar();
    } catch (error, pila) {
      FlutterError.reportError(
        FlutterErrorDetails(
          exception: error,
          stack: pila,
          library: 'refresco_de_marca',
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) => CupertinoSliverRefreshControl(
    refreshTriggerPullDistance: umbral,
    refreshIndicatorExtent: umbral * 0.75,
    onRefresh: _protegido,
    builder: (context, modo, tirado, disparo, extension) {
      final refrescando = modo == RefreshIndicatorMode.refresh;
      final avance = refrescando ? 1.0 : avanceDeTiron(tirado, disparo);
      return Center(
        child: _MarcaQueGira(
          avance: avance,
          girando: refrescando,
          tamano: tamano,
        ),
      );
    },
  );
}

class _MarcaQueGira extends StatefulWidget {
  const _MarcaQueGira({
    required this.avance,
    required this.girando,
    required this.tamano,
  });

  final double avance;
  final bool girando;
  final double tamano;

  @override
  State<_MarcaQueGira> createState() => _MarcaQueGiraState();
}

class _MarcaQueGiraState extends State<_MarcaQueGira>
    with SingleTickerProviderStateMixin {
  late final AnimationController _giro = AnimationController(
    vsync: this,
    duration: Movimiento.reintento,
  );

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _sincronizar();
  }

  @override
  void didUpdateWidget(_MarcaQueGira anterior) {
    super.didUpdateWidget(anterior);
    _sincronizar();
  }

  void _sincronizar() {
    final gira = widget.girando && !reducirMovimiento(context);
    if (gira && !_giro.isAnimating) {
      _giro.repeat();
    } else if (!gira && _giro.isAnimating) {
      _giro.stop();
      _giro.value = 0;
    }
  }

  @override
  void dispose() {
    _giro.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Semantics(
      label: widget.girando ? 'Actualizando' : 'Tirá para actualizar',
      liveRegion: widget.girando,
      excludeSemantics: true,
      child: RepaintBoundary(
        child: RotationTransition(
          turns: _giro,
          child: Marca(
            tamano: widget.tamano,
            avance: widget.avance,
            colorDelTrazo: t.brand,
          ),
        ),
      ),
    );
  }
}
