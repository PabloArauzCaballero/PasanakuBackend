import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/obligacion_abierta.dart';
import 'dominio/proveedores_de_obligaciones.dart';
import 'textos_del_aporte.dart';

/// UX-M-01: el camino a pagar la cuota. La acción principal cuando hay algo por pagar:
/// «Aportar Bs 500,00 · vence el 5 dic 2026», que abre esa cuota por su id. Sin cuotas no
/// se dibuja nada; si la lectura no existe todavía, se ve apagado con el motivo.
class AccesoAlAporte extends ConsumerWidget {
  const AccesoAlAporte({super.key, required this.participanteId});
  final String participanteId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    if (participanteId.isEmpty) return const SizedBox.shrink();
    final abiertas = ref.watch(obligacionesAbiertasProvider(participanteId));
    final Widget boton = switch (abiertas) {
      AsyncData(value: final l) when l.isEmpty => const SizedBox.shrink(),
      AsyncData(value: final l) => _Pagar(l.first),
      AsyncError(error: LecturaDeCuotaNoDisponible()) => const Boton(
        texto: TextosDelAporte.aportarCuota,
        variante: BotonVariante.urgencia,
        expandido: true,
        motivoDeBloqueo: TextosDelAporte.sinLectura,
        onPressed: null,
      ),
      AsyncError() => const Boton(
        texto: TextosDelAporte.aportarCuota,
        variante: BotonVariante.urgencia,
        expandido: true,
        motivoDeBloqueo: TextosDelAporte.noSeLeyo,
        onPressed: null,
      ),
      _ => const SizedBox.shrink(),
    };
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s3),
      child: boton,
    );
  }
}

class _Pagar extends StatelessWidget {
  const _Pagar(this.o);
  final ObligacionAbierta o;

  @override
  Widget build(BuildContext context) {
    final vence = o.vence;
    return Boton(
      key: const ValueKey('aportar-cuota'),
      texto: TextosDelAporte.aportarProxima(
        formatearMonto(monto: o.pendiente.monto, moneda: o.pendiente.moneda),
        vence == null ? null : Fecha.formatearDia(DateTime.parse(vence)),
      ),
      variante: BotonVariante.urgencia,
      expandido: true,
      onPressed: () =>
          context.push('/pasanaku/obligaciones/${o.obligacionId}/aportar'),
    );
  }
}
