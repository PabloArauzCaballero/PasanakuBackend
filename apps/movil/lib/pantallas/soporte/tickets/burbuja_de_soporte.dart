import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'proveedores.dart';
import 'textos_de_tickets.dart';
import 'ticket.dart';

/// Un mensaje del ticket. No es `BurbujaDeMensaje` del chat: esa le dice «Socio» al otro
/// lado y trae reacciones, borrado y denuncia, que acá no existen.
class BurbujaDeSoporte extends StatelessWidget {
  const BurbujaDeSoporte({
    super.key,
    required this.mensaje,
    required this.ticketId,
  });
  final MensajeDeTicket mensaje;
  final String ticketId;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final m = mensaje;
    final quien = m.esMio ? TextosDeTickets.vos : TextosDeTickets.soporte;
    return LayoutBuilder(
      builder: (context, limites) => Align(
        alignment: m.esMio
            ? AlignmentDirectional.centerEnd
            : AlignmentDirectional.centerStart,
        child: ConstrainedBox(
          constraints: BoxConstraints(
            // Con tope: en escritorio una línea no cruza toda la pantalla.
            maxWidth: (limites.maxWidth * 0.82).clamp(0, Espacio.s7 * 10),
          ),
          child: DecoratedBox(
            decoration: BoxDecoration(
              color: m.esMio ? t.brandBg : t.surface,
              // En claro, la superficie y el fondo casi no se distinguen: el borde la recorta.
              border: Border.all(color: t.border),
              borderRadius: BorderRadius.circular(Radios.lg),
            ),
            child: Padding(
              padding: const EdgeInsets.all(Espacio.s3),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(quien, style: Tipo.etiqueta.copyWith(color: t.text2)),
                  const SizedBox(height: Espacio.s1),
                  if (m.adjuntoId case final a?) ...[
                    _Foto(ticketId: ticketId, adjuntoId: a),
                    const SizedBox(height: Espacio.s2),
                  ],
                  if (m.texto case final x?)
                    SelectableText(
                      x,
                      style: Tipo.cuerpo.copyWith(color: t.text),
                    ),
                  const SizedBox(height: Espacio.s1),
                  Text(
                    Fecha.formatear(m.enviadoEn),
                    style: Tipo.ayuda.copyWith(color: t.text2),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// Alto estable (no empuja el hilo al cargar), texto alternativo y respaldo si falla:
/// la URL es temporal, así que tocar pide otra.
class _Foto extends ConsumerWidget {
  const _Foto({required this.ticketId, required this.adjuntoId});
  final String ticketId;
  final String adjuntoId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final clave = (ticketId: ticketId, adjuntoId: adjuntoId);
    Widget respaldo() => Semantics(
      button: true,
      child: InkWell(
        onTap: () => ref.invalidate(urlDeFotoProvider(clave)),
        child: Center(
          child: Padding(
            padding: const EdgeInsets.all(Espacio.s3),
            child: Text(
              TextosDeTickets.fotoNoCargo,
              textAlign: TextAlign.center,
              style: Tipo.cuerpoChico.copyWith(color: t.text2),
            ),
          ),
        ),
      ),
    );
    return ClipRRect(
      borderRadius: BorderRadius.circular(Radios.md),
      child: AspectRatio(
        aspectRatio: 4 / 3,
        child: ColoredBox(
          color: t.surface,
          child: ref
              .watch(urlDeFotoProvider(clave))
              .when(
                loading: () => Semantics(
                  label: TextosDeTickets.foto,
                  child: const SizedBox.expand(),
                ),
                error: (_, _) => respaldo(),
                data: (u) => Image(
                  image: ref.watch(imagenDeFotoProvider)(u),
                  fit: BoxFit.contain,
                  semanticLabel: TextosDeTickets.foto,
                  errorBuilder: (_, _, _) => respaldo(),
                ),
              ),
        ),
      ),
    );
  }
}
