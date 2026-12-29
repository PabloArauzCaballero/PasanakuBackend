import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'anular_invitacion.dart';
import 'dominio/cu69_invitaciones_pendientes.dart';
import 'textos_invitacion.dart';

/// «Invitaciones sin usar» de este grupo, cada una con su «Anular la invitación» (312).
class InvitacionesPendientes extends ConsumerWidget {
  const InvitacionesPendientes({super.key, required this.grupoId});

  final String grupoId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final valor = ref.watch(invitacionesPendientesProvider(grupoId));
    // Quien no administra no ve ni el título.
    if (valor.hasValue && valor.value == null) return const SizedBox.shrink();
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const SizedBox(height: Espacio.s6),
        Semantics(
          header: true,
          child: Text(
            TextosInvitacion.pendientesTitulo,
            style: Tipo.titulo2.copyWith(color: t.text),
          ),
        ),
        const SizedBox(height: Espacio.s2),
        EstadoDePantalla<List<InvitacionPendiente>?>(
          valor: valor,
          vacio: (lista) => lista == null || lista.isEmpty,
          mensajeVacio: TextosInvitacion.pendientesVacio,
          etiquetaDeCarga: TextosInvitacion.pendientesCargando,
          reintentar: () =>
              ref.invalidate(invitacionesPendientesProvider(grupoId)),
          exito: (lista) => Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              for (final invitacion in lista!)
                _Pendiente(
                  key: ValueKey(invitacion.invitacionId),
                  grupoId: grupoId,
                  invitacion: invitacion,
                ),
            ],
          ),
        ),
      ],
    );
  }
}

class _Pendiente extends StatelessWidget {
  const _Pendiente({
    super.key,
    required this.grupoId,
    required this.invitacion,
  });

  final String grupoId;
  final InvitacionPendiente invitacion;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final nombre = invitacion.nombreSugerido;
    final celular = invitacion.telefonoEnmascarado;
    return Container(
      margin: const EdgeInsets.only(bottom: Espacio.s3),
      padding: const EdgeInsets.all(Espacio.s3),
      decoration: BoxDecoration(
        color: t.surface2,
        borderRadius: BorderRadius.circular(Radios.md),
        border: Border.all(color: t.border, width: Borde.fino),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            nombre == null || nombre.isEmpty ? celular : '$nombre · $celular',
            style: Tipo.cuerpo.copyWith(color: t.text),
          ),
          Text(
            TextosInvitacion.invitacionVence(
              Fecha.formatear(invitacion.expiraEn.toUtc().toIso8601String()),
            ),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          AnularInvitacion(
            grupoId: grupoId,
            telefono: celular,
            invitacionId: invitacion.invitacionId,
            alAnular: () {},
          ),
        ],
      ),
    );
  }
}
