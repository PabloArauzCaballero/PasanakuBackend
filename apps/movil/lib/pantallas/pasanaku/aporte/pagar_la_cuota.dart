import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cu13_cuenta_propia.dart';
import '../../billetera/confirmar_operacion.dart';
import '../dominio/cu21_pagar_cuota_con_saldo.dart';
import 'dominio/obligacion_abierta.dart';
import 'textos_del_aporte.dart';

/// Pide el código mostrando la cuota y su importe, y la paga. Si un intento quedó sin respuesta,
/// repite ese mismo sin pedir otro código.
Future<void> pagarLaCuota(
  BuildContext context,
  WidgetRef ref,
  ObligacionAbierta cuota,
) => ref
    .read(pagarCuotaConSaldoProvider(cuota.obligacionId).notifier)
    .pagar(
      pendiente: cuota.pendiente,
      cuentaId: () async =>
          (await ref.read(cuentaPropiaProvider.future))?.cuentaId,
      confirmar: (que) async => context.mounted
          ? await confirmarOperacion(
              context,
              operacion: que,
              destinatario: TextosDelAporte.tuCuota,
              textos: TextosDeLoQueSeConfirma.cuota,
            )
          : null,
    );
