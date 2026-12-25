import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:flutter/widgets.dart';

import '../../dominio/operacion_sin_respuesta.dart';
import 'textos_de_pago.dart';

/// ¿El fallo deja en duda si el pago salió? Lo decide `errorDeOperacion`, que sabe si ya había duda.
bool pagoEnDuda(Object error) => error is ErrorEnDuda;

/// Qué pasó con el pago. Lo que cambia entre los dos casos es si se movió plata: por eso el
/// título lo dice siempre.
class FalloDelPago extends StatelessWidget {
  const FalloDelPago({super.key, required this.error, required this.enDuda});
  final Object error;
  final bool enDuda;

  @override
  Widget build(BuildContext context) => Alerta(
    titulo: enDuda ? TextosDePago.enDuda : TextosDePago.noSePago,
    detalle: enDuda
        ? TextosDePago.enDudaDetalle
        : error is ErrorPresentable
        ? (error as ErrorPresentable).mensaje
        : null,
    tono: enDuda ? Tono.aviso : Tono.error,
  );
}
