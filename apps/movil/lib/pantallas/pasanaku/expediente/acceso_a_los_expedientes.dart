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

/// El camino a los casos desde «Tus grupos» y desde «mi estado». Con uno que espera respuesta lo dice arriba, con la
/// fecha; si no se pudieron traer, deja igual el enlace: nadie se queda sin defenderse por un corte.
/// Sin casos no ocupa nada.
class AccesoALosExpedientes extends ConsumerWidget {
  const AccesoALosExpedientes({super.key, this.aunSinLeer = true});

  /// Si no se pudieron traer, igual ofrece el camino. En «Tus grupos» no: ahí el corte ya se dice.
  final bool aunSinLeer;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final leidos = ref.watch(misExpedientesProvider);
    final casos = leidos.value ?? const <MiExpediente>[];
    final urgente =
        (casos.where((e) => e.situacion.esperaALaPersona).toList()
              ..sort(_porVencimiento))
            .firstOrNull;
    final limite = urgente?.limite;
    // Un servidor que todavía no tiene la operación contesta 4xx: no se ofrece lo que no anda.
    final cortado = switch (leidos.error) {
      null => false,
      ErrorDeApi(:final estado) => estado >= 500,
      _ => true,
    };
    if (urgente == null && casos.isEmpty && !(cortado && aunSinLeer)) {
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
            detalle: limite == null
                ? TextosDelExpediente.estado(urgente.situacion)
                : TextosDelExpediente.respondeHasta(fechaDelCaso(limite)),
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

/// El que vence primero va antes; el que todavía no tiene fecha, al final.
int _porVencimiento(MiExpediente a, MiExpediente b) {
  final (x, y) = (a.limite, b.limite);
  if (x == null || y == null) return x == y ? 0 : (x == null ? 1 : -1);
  return x.compareTo(y);
}
