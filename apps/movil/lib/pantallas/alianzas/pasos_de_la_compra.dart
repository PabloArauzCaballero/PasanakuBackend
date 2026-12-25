import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/compra.dart';
import 'textos_de_mis_compras.dart';

/// En qué está una compra, como un camino de tres pasos: plata apartada, retiro y entrega
/// confirmada. El estado de cada paso se dice con palabras al lector y con un dibujo distinto,
/// no solo con color. Una compra cancelada o rechazada no tiene camino: lo dice la pantalla.
class PasosDeLaCompra extends StatelessWidget {
  const PasosDeLaCompra({super.key, required this.compra});
  final Compra compra;

  /// Cuántos pasos están hechos, o `null` si la compra se cerró sin entrega.
  static int? hechos(MiCompraEstadoEnum e) => switch (e) {
    MiCompraEstadoEnum.PENDIENTE_RETENCION => 0,
    MiCompraEstadoEnum.RETENIDA => 1,
    MiCompraEstadoEnum.ENTREGA_CONFIRMADA ||
    MiCompraEstadoEnum.PAGADA ||
    MiCompraEstadoEnum.PAGO_FALLIDO => 3,
    MiCompraEstadoEnum.RECHAZADA || MiCompraEstadoEnum.LIBERADA => null,
  };

  @override
  Widget build(BuildContext context) {
    final listos = hechos(compra.estado);
    if (listos == null) return const SizedBox.shrink();
    final entregada = compra.entregadaEn;
    final pasos = [
      (
        listos == 0
            ? TextosDeMisCompras.pasoAPagar
            : TextosDeMisCompras.pasoApartada,
        listos == 0
            ? TextosDeMisCompras.pasoAPagarDetalle
            : TextosDeMisCompras.pasoApartadaDetalle,
      ),
      (
        TextosDeMisCompras.pasoRetiro,
        compra.sucursal == null
            ? TextosDeMisCompras.pasoRetiroPorMensaje
            : TextosDeMisCompras.pasoRetiroDetalle,
      ),
      (
        TextosDeMisCompras.pasoEntrega,
        entregada == null
            ? null
            : TextosDeMisCompras.entregadaEl(
                Fecha.formatear(
                  entregada.toUtc().toIso8601String(),
                  conHora: false,
                ),
                pagada: compra.estado == MiCompraEstadoEnum.PAGADA,
              ),
      ),
    ];
    return Column(
      children: [
        for (final (i, (titulo, detalle)) in pasos.indexed)
          _Paso(
            titulo: titulo,
            // Se explica lo que importa ahora: dónde está la plata y qué sigue.
            detalle: listos == 3
                ? (i == 2 ? detalle : null)
                : (i <= listos ? detalle : null),
            estado: i < listos
                ? _Estado.hecho
                : i == listos
                ? _Estado.enCurso
                : _Estado.pendiente,
            ultimo: i == pasos.length - 1,
          ),
      ],
    );
  }
}

enum _Estado {
  hecho('hecho'),
  enCurso('en curso'),
  pendiente('pendiente');

  const _Estado(this.texto);
  final String texto;
}

class _Paso extends StatelessWidget {
  const _Paso({
    required this.titulo,
    required this.detalle,
    required this.estado,
    required this.ultimo,
  });
  final String titulo;
  final String? detalle;
  final _Estado estado;
  final bool ultimo;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final hecho = estado == _Estado.hecho;
    final pendiente = estado == _Estado.pendiente;
    final d = detalle;
    return Semantics(
      container: true,
      label: '$titulo, ${estado.texto}${d == null ? '' : '. $d'}',
      excludeSemantics: true,
      child: IntrinsicHeight(
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Column(
              children: [
                Container(
                  width: Espacio.s5,
                  height: Espacio.s5,
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: hecho ? t.verdeSolido : t.surface,
                    border: Border.all(
                      color: pendiente ? t.fieldBorder : t.verdeSolido,
                      width: Borde.desfase,
                    ),
                  ),
                  child: hecho
                      ? Icon(
                          IconosDeMarca.tilde,
                          size: Espacio.s4 - Espacio.s1,
                          color: t.sobreVerdeSolido,
                        )
                      : null,
                ),
                if (!ultimo)
                  Expanded(
                    child: Container(
                      width: Borde.desfase,
                      color: hecho ? t.verdeSolido : t.border,
                    ),
                  ),
              ],
            ),
            const SizedBox(width: Espacio.s3),
            Expanded(
              child: Padding(
                padding: const EdgeInsets.only(bottom: Espacio.s4),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      titulo,
                      style: Tipo.cuerpoFuerte.copyWith(
                        color: pendiente ? t.text2 : t.text,
                      ),
                    ),
                    if (d != null)
                      Text(d, style: Tipo.cuerpoChico.copyWith(color: t.text2)),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
