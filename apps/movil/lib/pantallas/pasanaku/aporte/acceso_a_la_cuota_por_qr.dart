import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/proveedores_de_obligaciones.dart';
import 'textos_de_la_cuota_por_qr.dart';

/// La otra forma de pagar la cuota. Solo aparece si el SERVIDOR la ofrece y la cuota se puede
/// pagar; al volver se relee la cuota.
class AccesoALaCuotaPorQr extends ConsumerWidget {
  const AccesoALaCuotaPorQr({super.key, required this.obligacionId});
  final String obligacionId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final c = ref.watch(obligacionProvider(obligacionId)).value;
    if (c == null || !c.cuotaPorQr || !c.admitePago || c.pagoEnProceso) {
      return const SizedBox.shrink();
    }
    return Padding(
      padding: const EdgeInsets.only(top: Espacio.s3),
      child: Boton(
        texto: TextosDeLaCuotaPorQr.acceso,
        variante: BotonVariante.secundario,
        expandido: true,
        onPressed: () async {
          await context.push(
            '/pasanaku/obligaciones/$obligacionId/pagar-por-qr',
          );
          if (context.mounted) {
            ref.invalidate(obligacionProvider(obligacionId));
          }
        },
      ),
    );
  }
}
