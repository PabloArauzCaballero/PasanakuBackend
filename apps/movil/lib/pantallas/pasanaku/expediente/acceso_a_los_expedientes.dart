import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../dominio/errores.dart';
import 'dominio/mi_expediente.dart';
import 'dominio/mis_expedientes.dart';
import 'rutas_del_expediente.dart';
import 'tarjeta_del_expediente.dart';
import 'textos_del_expediente.dart';

/// El camino a los casos desde «mi estado». Con uno que espera respuesta lo dice arriba, con la
/// fecha; si no se pudieron traer, deja igual el enlace: nadie se queda sin defenderse por un corte.
/// Sin casos no ocupa nada.
class AccesoALosExpedientes extends ConsumerWidget {
  const AccesoALosExpedientes({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final leidos = ref.watch(misExpedientesProvider);
    final casos = leidos.value ?? const <MiExpediente>[];
    final urgente =
        (casos.where((e) => e.limite != null).toList()
              ..sort((a, b) => a.limite!.compareTo(b.limite!)))
            .firstOrNull;
    // Un servidor que todavía no tiene la operación contesta 4xx: no se ofrece lo que no anda.
    final cortado = switch (leidos.error) {
      null => false,
      ErrorDeApi(:final estado) => estado >= 500,
      _ => true,
    };
    if (urgente == null && casos.isEmpty && !cortado) {
      return const SizedBox.shrink();
    }
    final Widget acceso = urgente == null
        ? Boton(
            key: const ValueKey('acceso-expedientes'),
            texto: TextosDelExpediente.verCasos,
            variante: BotonVariante.enlace,
            onPressed: () => context.push(rutaDeMisExpedientes),
          )
        : Alerta(
            key: const ValueKey('acceso-expediente-urgente'),
            titulo: TextosDelExpediente.motivo(urgente.tipo),
            detalle: TextosDelExpediente.respondeHasta(
              fechaDelCaso(urgente.limite!),
            ),
            tono: Tono.aviso,
            accion: Boton(
              key: const ValueKey('acceso-expedientes'),
              texto: TextosDelExpediente.verCaso,
              variante: BotonVariante.secundario,
              onPressed: () => context.push(rutaDelExpediente(urgente.id)),
            ),
          );
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s4),
      child: acceso,
    );
  }
}
