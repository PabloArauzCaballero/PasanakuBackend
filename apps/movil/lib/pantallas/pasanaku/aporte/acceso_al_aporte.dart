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
/// «Aportar Bs 500,00 · vence el 5 dic 2026», que abre esa cuota por su id, y debajo qué
/// pasa si no se paga (R3-14), con la fecha del servidor. Sin cuotas no se dibuja nada; si
/// no se pudo leer, se ve apagado con el motivo.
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
      AsyncError(:final error) => _Apagado(switch (error) {
        LecturaDeCuotaNoDisponible() => TextosDelAporte.sinLectura,
        CuotaNoEncontrada() => TextosDelAporte.noEncontrada,
        _ => TextosDelAporte.noSeLeyo,
      }),
      _ => const SizedBox.shrink(),
    };
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s3),
      child: boton,
    );
  }
}

class _Apagado extends StatelessWidget {
  const _Apagado(this.motivo);
  final String motivo;

  @override
  Widget build(BuildContext context) => Boton(
    texto: TextosDelAporte.aportarCuota,
    variante: BotonVariante.urgencia,
    expandido: true,
    motivoDeBloqueo: motivo,
    onPressed: null,
  );
}

class _Pagar extends StatelessWidget {
  const _Pagar(this.o);
  final ObligacionAbierta o;

  @override
  Widget build(BuildContext context) {
    // Fecha de calendario: `formatearDia`, sin corrimiento de zona.
    final vence = Fecha.formatearDia(o.vence);
    final importe = formatearMonto(
      monto: o.pendiente.monto,
      moneda: o.pendiente.moneda,
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Boton(
          key: const ValueKey('aportar-cuota'),
          // P-22: una cuota vencida (o reversada después de vencer) no dice «vence».
          texto: o.vencida
              ? TextosDelAporte.aportarVencida(importe, vence)
              : TextosDelAporte.aportarProxima(importe, vence),
          variante: BotonVariante.urgencia,
          expandido: true,
          onPressed: () =>
              context.push('/pasanaku/obligaciones/${o.obligacionId}/aportar'),
        ),
        const SizedBox(height: Espacio.s2),
        Text(
          o.vencida
              ? TextosDelAporte.vencidaSigue
              : TextosDelAporte.siNoPagas(vence),
          style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
        ),
      ],
    );
  }
}
