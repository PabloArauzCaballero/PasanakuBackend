import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu10_seguimiento_de_recarga.dart' show ahoraProvider;

import 'dominio/compra.dart';
import 'dominio/reclamo_de_entrega.dart';
import 'hoja_del_reclamo.dart';
import 'textos_del_reclamo.dart';

/// En qué está el reclamo de una compra y qué puede hacer la persona. Sin reclamo no ocupa nada.
class AvisoDelReclamo extends ConsumerWidget {
  const AvisoDelReclamo({super.key, required this.compra});
  final Compra compra;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final r = compra.reclamo;
    if (r == null) return const SizedBox.shrink();
    final vence = r.venceEn;
    final Widget? aviso = switch (r) {
      ReclamoDeEntrega(esperaRespuesta: true) => Alerta(
        key: const ValueKey('reclamo-abierto'),
        titulo: TextosDelReclamo.titulo,
        detalle: [
          TextosDelReclamo.detalle(
            vence == null
                ? null
                : Fecha.formatear(
                    vence.toUtc().toIso8601String(),
                    conHora: false,
                  ),
            vencido:
                vence != null && vence.isBefore(ref.watch(ahoraProvider)()),
          ),
          if (compra.puedeRetirar) TextosDelReclamo.siLaTenes,
        ].join('\n\n'),
        tono: Tono.aviso,
        accion: Boton(
          key: const ValueKey('reclamo-responder'),
          texto: TextosDelReclamo.noLaRecibi,
          variante: BotonVariante.secundario,
          onPressed: () => HojaDelReclamo.mostrar(context, compra),
        ),
      ),
      ReclamoDeEntrega(vivo: true) => Alerta(
        key: const ValueKey('reclamo-en-revision'),
        titulo: TextosDelReclamo.enRevision,
        detalle:
            '${r.respondido ? TextosDelReclamo.respondiste : ''}'
            '${TextosDelReclamo.enRevisionDetalle}',
      ),
      _ when compra.aplicandoLaDecision => const Alerta(
        key: ValueKey('reclamo-aplicando'),
        titulo: TextosDelReclamo.aplicando,
        detalle: TextosDelReclamo.aplicandoDetalle,
      ),
      _ => switch (r.resultado) {
        ResultadoDelReclamo.delNegocio => const Alerta(
          titulo: TextosDelReclamo.delNegocio,
        ),
        ResultadoDelReclamo.delCliente => const Alerta(
          titulo: TextosDelReclamo.delCliente,
          tono: Tono.ok,
        ),
        // Mostró el código: es una entrega como cualquier otra.
        ResultadoDelReclamo.conCodigo || null => null,
      },
    };
    if (aviso == null) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s4),
      child: aviso,
    );
  }
}
