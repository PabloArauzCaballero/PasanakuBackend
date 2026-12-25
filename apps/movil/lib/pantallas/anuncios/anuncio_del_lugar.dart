import 'dart:async';

import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/anuncio.dart';
import 'textos.dart';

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
          child: _Tarjeta(
            anuncio: anuncio,
            alTocar: socio == null ? null : () => _abrir(socio),
          ),
        ),
      ),
    );
  }
}

class _Tarjeta extends StatelessWidget {
  const _Tarjeta({required this.anuncio, required this.alTocar});

  final Anuncio anuncio;
  final VoidCallback? alTocar;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final d = anuncio.datos;
    final imagen = anuncio.imagen;
    final texto = d.texto;
    return Semantics(
      container: true,
      button: alTocar != null,
      label: TextosDeAnuncios.etiqueta(d.anunciante, d.titulo, texto),
      hint: alTocar == null ? null : TextosDeAnuncios.verTienda,
      onTap: alTocar,
      excludeSemantics: true,
      child: Tarjeta(
        nivel: NivelDeTarjeta.plana,
        onTap: alTocar,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _Marca(anunciante: d.anunciante),
            const SizedBox(height: Espacio.s3),
            if (imagen != null) ...[
              ClipRRect(
                borderRadius: BorderRadius.circular(Radios.md),
                child: AspectRatio(
                  // La misma proporción que la vista previa del backoffice.
                  aspectRatio: 2,
                  child: ColoredBox(
                    color: t.surface2,
                    child: LayoutBuilder(
                      builder: (context, l) => Image(
                        image: ResizeImage.resizeIfNeeded(
                          (l.maxWidth * MediaQuery.devicePixelRatioOf(context))
                              .ceil(),
                          null,
                          MemoryImage(imagen),
                        ),
                        fit: BoxFit.cover,
                        width: double.infinity,
                        height: double.infinity,
                        errorBuilder: (_, _, _) => const SizedBox.shrink(),
                      ),
                    ),
                  ),
                ),
              ),
              const SizedBox(height: Espacio.s3),
            ],
            Text(d.titulo, style: Theme.of(context).textTheme.titleMedium),
            if (texto != null && texto.isNotEmpty) ...[
              const SizedBox(height: Espacio.s1),
              Text(texto, style: Tipo.cuerpo.copyWith(color: t.text2)),
            ],
            if (alTocar != null) ...[
              const SizedBox(height: Espacio.s3),
              Row(
                children: [
                  Flexible(
                    child: Text(
                      TextosDeAnuncios.verTienda,
                      style: Theme.of(
                        context,
                      ).textTheme.labelLarge?.copyWith(color: t.brandTexto),
                    ),
                  ),
                  const SizedBox(width: Espacio.s1),
                  Icon(
                    IconosDeMarca.siguiente,
                    size: Espacio.s4,
                    color: t.brandTexto,
                  ),
                ],
              ),
            ],
          ],
        ),
      ),
    );
  }
}

/// «Publicidad» primero, con su borde: no se confunde con una tarjeta de la casa.
class _Marca extends StatelessWidget {
  const _Marca({required this.anunciante});
  final String anunciante;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final letra = Theme.of(context).textTheme.labelMedium;
    return Wrap(
      spacing: Espacio.s2,
      runSpacing: Espacio.s1,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        DecoratedBox(
          decoration: BoxDecoration(
            border: Border.all(color: t.text2, width: Borde.fino),
            borderRadius: BorderRadius.circular(Radios.sm),
          ),
          child: Padding(
            padding: const EdgeInsets.symmetric(
              horizontal: Espacio.s2,
              vertical: Espacio.s1,
            ),
            child: Text(
              TextosDeAnuncios.marca,
              style: letra?.copyWith(color: t.text),
            ),
          ),
        ),
        Text(
          TextosDeAnuncios.de(anunciante),
          style: letra?.copyWith(color: t.text2),
        ),
      ],
    );
  }
}
