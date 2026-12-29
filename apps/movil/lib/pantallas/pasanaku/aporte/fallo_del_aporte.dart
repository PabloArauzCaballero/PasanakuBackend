import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:flutter/widgets.dart';

import '../../../dominio/operacion_sin_respuesta.dart';
import '../dominio/cu21_pagar_cuota_con_saldo.dart';
import 'dominio/motivos_del_aporte.dart';
import 'textos_del_aporte.dart';

/// Qué pasó con el pago de la cuota: no se sabe, no salió, una regla lo rechazó o se puede reintentar.
class FalloDelAporte extends StatelessWidget {
  const FalloDelAporte({
    super.key,
    required this.error,
    required this.reintentar,
  });
  final Object error;
  final VoidCallback reintentar;

  @override
  Widget build(BuildContext context) => switch (error) {
    ErrorEnDuda() => const Alerta(
      titulo: TextosDelAporte.enDuda,
      detalle: TextosDelAporte.enDudaDetalle,
      tono: Tono.aviso,
    ),
    PagoQueNoSalio() => const Alerta(
      titulo: TextosDelAporte.noSalio,
      detalle: TextosDelAporte.noSalioDetalle,
      tono: Tono.info,
    ),
    final e when esRechazoDeRegla(e) => Alerta(
      titulo: (e as ErrorPresentable).mensaje,
      tono: Tono.aviso,
    ),
    final e => EstadoError(error: e, reintentar: reintentar),
  };
}
