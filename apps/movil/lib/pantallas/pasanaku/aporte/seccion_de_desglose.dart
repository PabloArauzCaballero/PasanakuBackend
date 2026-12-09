import 'package:aportaya_diseno/moleculas/desglose_de_cobro.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/desglose_de_la_cuota.dart';

/// H6.S2.M9 · el desglose del cobro de la cuota, o nada. Sin contrato, con una lectura caída
/// o con líneas que no suman el total, no se dibuja: el botón «Aportar» ya dice el importe y
/// un desglose dudoso es peor que ninguno.
class SeccionDeDesglose extends ConsumerWidget {
  const SeccionDeDesglose({super.key, required this.obligacionId});
  final String obligacionId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final d = ref.watch(desgloseDeLaCuotaProvider(obligacionId)).value;
    if (d == null || !d.cuadra) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: Espacio.s3),
      child: DesgloseDeCobro(lineas: d.lineas, neto: d.total, moneda: d.moneda),
    );
  }
}
