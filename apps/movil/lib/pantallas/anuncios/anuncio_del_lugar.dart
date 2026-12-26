import 'dart:async';

import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/anuncio.dart';
import 'tarjeta_de_anuncio.dart';

/// El anuncio de un lugar, siempre marcado «Publicidad». Sin anuncio no se ve nada.
///
/// Se pide **recién cuando el lugar está a la vista** (la vista se le cobra a quien
/// anuncia): la pestaña activa, la pantalla al frente y [_asoma] libres para que lo primero
/// del anuncio se vea sin seguir desplazando.
/// Al aparecer empuja lo que sigue, así que durante [_gracia] no responde al toque: un dedo
/// que iba a otra cosa no abre un anuncio.
class AnuncioDelLugar extends ConsumerStatefulWidget {
  const AnuncioDelLugar(this.lugar, {super.key, this.alFinal = false});

  final LugarDeAnuncio lugar;

  /// Es lo último de la lista: guarda debajo el aire que hace falta para que asome, porque
  /// si no la lista termina antes y el anuncio nunca se pediría.
  final bool alFinal;

  @override
  ConsumerState<AnuncioDelLugar> createState() => _AnuncioDelLugarState();
}

class _AnuncioDelLugarState extends ConsumerState<AnuncioDelLugar> {
  static const _gracia = Duration(milliseconds: 700);
  static const _asoma = Espacio.s7 * 2;

  ScrollPosition? _lista;
  Timer? _espera;
  bool _tocable = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final lista = Scrollable.maybeOf(context)?.position;
    if (lista != _lista) {
      _lista?.removeListener(_mirar);
      _lista = lista?..addListener(_mirar);
    }
    // También corre al volver a la pestaña o al cerrar lo que tapaba la pantalla.
    WidgetsBinding.instance.addPostFrameCallback((_) => _mirar());
  }

  @override
  void dispose() {
    _lista?.removeListener(_mirar);
    _espera?.cancel();
    super.dispose();
  }

  void _mirar() {
    if (!mounted || !_estaALaVista()) return;
    unawaited(ref.read(anuncioProvider(widget.lugar).notifier).pedir());
  }

  bool _estaALaVista() {
    if (!TickerMode.valuesOf(context).enabled) return false;
    if (!(ModalRoute.of(context)?.isCurrent ?? true)) return false;
    final caja = context.findRenderObject();
    if (caja is! RenderBox || !caja.attached || !caja.hasSize) return false;
    final visible = Scrollable.maybeOf(context)?.context.findRenderObject();
    if (visible is! RenderBox || !visible.hasSize) return true;
    final arriba = caja.localToGlobal(Offset.zero, ancestor: visible).dy;
    return arriba >= 0 && arriba + _asoma <= visible.size.height;
  }

  void _abrir(String socioId) {
    unawaited(ref.read(anuncioProvider(widget.lugar).notifier).tocar());
    unawaited(
      context.pushNamed('alianzas.socio', pathParameters: {'socioId': socioId}),
    );
  }

  @override
  Widget build(BuildContext context) {
    final anuncio = ref.watch(anuncioProvider(widget.lugar));
    if (anuncio == null) {
      return SizedBox(
        width: double.infinity,
        height: widget.alFinal ? _asoma : 0,
      );
    }
    if (!_tocable) {
      _espera ??= Timer(_gracia, () => setState(() => _tocable = true));
    }
    final socio = anuncio.datos.socioId;
    return IgnorePointer(
      ignoring: !_tocable,
      child: Padding(
        padding: const EdgeInsets.only(top: Espacio.s5),
        child: TweenAnimationBuilder<double>(
          tween: Tween(begin: 0, end: 1),
          duration: duracion(context, Movimiento.entrada),
          curve: Movimiento.llega,
          builder: (_, v, hijo) => Opacity(opacity: v, child: hijo),
          child: TarjetaDeAnuncio(
            anuncio: anuncio,
            alTocar: socio == null ? null : () => _abrir(socio),
          ),
        ),
      ),
    );
  }
}
