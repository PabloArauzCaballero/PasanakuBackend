import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/cu69_invitaciones_pendientes.dart';
import 'textos_invitacion.dart';

/// El camino desde el grupo a «Invitar a un número». Quién puede lo dice el servidor: si
/// contesta la lista de sus invitaciones, puede; si no (o todavía no contestó), no se ofrece.
class BotonInvitarAUnNumero extends ConsumerWidget {
  const BotonInvitarAUnNumero({super.key, required this.grupoId});

  final String grupoId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final puede =
        ref.watch(invitacionesPendientesProvider(grupoId)).asData?.value !=
        null;
    if (!puede) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: Espacio.s3),
      child: Boton(
        key: const ValueKey('invitar-a-un-numero'),
        texto: TextosInvitacion.aUnNumero,
        icono: IconosDeMarca.agregarPersona,
        variante: BotonVariante.secundario,
        expandido: true,
        onPressed: () =>
            context.push('/pasanaku/grupos/$grupoId/invitar/numero'),
      ),
    );
  }
}
