import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import '../../dominio/duda_anterior.dart';
import '../../dominio/operacion_en_duda.dart' show OperacionEnDuda;
import 'textos_de_duda.dart';

/// Va delante de pagar, de transferir y de retirar: si quedó una operación en duda (se cerró la app, se
/// cortó la red), primero se sabe cómo terminó y recién después se muestra [hijo].
class ComprobarDudaAnterior extends ConsumerStatefulWidget {
  const ComprobarDudaAnterior({super.key, required this.hijo});
  final Widget hijo;

  @override
  ConsumerState<ComprobarDudaAnterior> createState() =>
      _ComprobarDudaAnteriorState();
}

class _ComprobarDudaAnteriorState extends ConsumerState<ComprobarDudaAnterior> {
  bool _seguir = false;

  void _comprobar() => ref.invalidate(dudaAnteriorProvider);

  /// Sin haberlo sabido: si la repite, es la misma, y el servidor no la hace dos veces.
  Future<void> _seguirIgual(OperacionEnDuda o) async {
    await ref.read(repeticionProvider).apartar(o);
    if (mounted) setState(() => _seguir = true);
  }

  @override
  Widget build(BuildContext context) {
    // Lo que quede en duda DESPUÉS lo resuelve la propia pantalla: esto mira una vez, al entrar.
    if (_seguir) return widget.hijo;
    final duda = ref.watch(dudaAnteriorProvider);
    if (duda.hasValue && !duda.isLoading && duda.value == null) {
      return widget.hijo;
    }
    return EstadoDePantalla<DudaResuelta?>(
      valor: duda,
      etiquetaDeCarga: TextosDeDuda.comprobando,
      mensajeVacio: TextosDeDuda.comprobando,
      reintentar: _comprobar,
      exito: (d) => _resultado(d!),
    );
  }

  Widget _resultado(DudaResuelta d) {
    final importe = switch (d.operacion.importe) {
      final i? => formatearMonto(monto: i.monto, moneda: i.moneda),
      null => null,
    };
    final haceMucho =
        ref.watch(ahoraProvider)().difference(d.operacion.desde) >
        plazoParaSeguirIgual;
    final (titulo, detalle, tono) = switch (d.como) {
      ResultadoDeLaDuda.salio => (
        TextosDeDuda.salio,
        TextosDeDuda.salioDetalle(importe),
        Tono.ok,
      ),
      ResultadoDeLaDuda.noSalio => (
        TextosDeDuda.noSalio,
        TextosDeDuda.noSalioDetalle(importe),
        Tono.info,
      ),
      ResultadoDeLaDuda.sinConfirmar => (
        TextosDeDuda.sinConfirmar,
        TextosDeDuda.sinConfirmarDetalle(importe),
        Tono.info,
      ),
      ResultadoDeLaDuda.sinSaber => (
        TextosDeDuda.sinSaber,
        [
          TextosDeDuda.sinSaberDetalle(importe),
          if (haceMucho) TextosDeDuda.sinSaberHaceMucho,
        ].join(' '),
        Tono.aviso,
      ),
    };
    final sinSaber = d.como == ResultadoDeLaDuda.sinSaber;
    return ListView(
      padding: const EdgeInsets.symmetric(vertical: Espacio.s4),
      children: [
        Semantics(
          liveRegion: true,
          child: Alerta(titulo: titulo, detalle: detalle, tono: tono),
        ),
        const SizedBox(height: Espacio.s4),
        Boton(
          texto: sinSaber ? TextosDeDuda.comprobarDeNuevo : TextosDeDuda.seguir,
          variante: BotonVariante.primario,
          expandido: true,
          onPressed: sinSaber
              ? _comprobar
              : () => setState(() => _seguir = true),
        ),
        const SizedBox(height: Espacio.s2),
        Boton(
          texto: TextosDeDuda.verMovimientos,
          variante: BotonVariante.secundario,
          expandido: true,
          onPressed: () => context.push('/billetera/extracto'),
        ),
        if (sinSaber && haceMucho)
          Boton(
            texto: TextosDeDuda.yaLosMire,
            variante: BotonVariante.enlace,
            expandido: true,
            onPressed: () => _seguirIgual(d.operacion),
          ),
      ],
    );
  }
}
