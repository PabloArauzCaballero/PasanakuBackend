import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'burbuja_de_soporte.dart';
import 'encuesta_del_ticket.dart';
import 'hilo_del_ticket.dart';
import 'pantalla_mis_tickets.dart' show tonoDe;
import 'proveedores.dart';
import 'reclamo_de_entrega.dart';
import 'textos_de_tickets.dart';
import 'ticket.dart';

/// El hilo de abajo hacia arriba: el estado del ticket al pie y de qué se trata arriba.
class MensajesDelTicket extends ConsumerWidget {
  const MensajesDelTicket({
    super.key,
    required this.estado,
    required this.alPedirAnteriores,
    required this.alCerrar,
    required this.alCalificar,
  });
  final EstadoDelHiloDeSoporte estado;
  final VoidCallback alPedirAnteriores;

  /// Nulo con la cuenta suspendida (CU-160): se lee y se contesta, no se cierra.
  final VoidCallback? alCerrar;
  final Future<void> Function(int, String) alCalificar;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final k = estado.ticket;
    final ms = estado.mensajes;
    final reclamo = k.reclamo;
    final aviso = TextosDeTickets.aviso(
      k.estado,
      k.estado == EstadoDeTicket.abierto
          ? ref.watch(atencionDeSoporteProvider).value
          : null,
    );
    final encabezado = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Semantics(
          header: true,
          child: Text(k.asunto, style: Tipo.titulo3.copyWith(color: t.text)),
        ),
        const SizedBox(height: Espacio.s2),
        Wrap(
          spacing: Espacio.s2,
          runSpacing: Espacio.s1,
          children: [
            ChipEstado(texto: k.estado.texto, tono: tonoDe(k.estado)),
            ChipEstado(texto: k.categoria.texto),
          ],
        ),
        if (k.referenciaTipo case final r?) ...[
          const SizedBox(height: Espacio.s2),
          Text(
            TextosDeTickets.sobre(r),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
        ],
        const SizedBox(height: Espacio.s3),
        if (reclamo != null) TarjetaDelReclamoDeEntrega(reclamo: reclamo),
        if (estado.hayAnteriores)
          Boton(
            texto: TextosDeTickets.anteriores,
            variante: BotonVariante.enlace,
            onPressed: alPedirAnteriores,
          ),
      ],
    );
    final pie = Semantics(
      liveRegion: true,
      child: Alerta(
        titulo: reclamo?.aviso.titulo ?? aviso.titulo,
        detalle: reclamo?.aviso.detalle ?? aviso.detalle,
        tono: reclamo?.aviso.tono ?? tonoDe(k.estado),
        accion:
            k.estado == EstadoDeTicket.cerrado ||
                (reclamo?.abierto ?? false) ||
                alCerrar == null
            ? null
            : Boton(
                texto: TextosDeTickets.cerrar,
                variante: BotonVariante.enlace,
                onPressed: alCerrar,
              ),
      ),
    );
    return ListView.separated(
      reverse: true,
      padding: const EdgeInsets.all(Espacio.s4),
      itemCount: ms.length + 2,
      separatorBuilder: (_, _) => const SizedBox(height: Espacio.s3),
      itemBuilder: (context, i) => i == 0
          ? Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: Espacio.s3,
              children: [
                pie,
                if (k.estado == EstadoDeTicket.cerrado)
                  EncuestaDelTicket(ticket: k, enviar: alCalificar),
              ],
            )
          : i == ms.length + 1
          ? encabezado
          : BurbujaDeSoporte(mensaje: ms[ms.length - i], ticketId: k.id),
    );
  }
}
