import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:flutter/widgets.dart';

import '../../dominio/errores.dart';
import 'textos_de_pago.dart';

/// ¿El fallo deja en duda si el pago salió? Sin respuesta o con un 5xx, sí: el servidor pudo
/// haberlo hecho. Con un rechazo (4xx), no: no se movió nada.
bool pagoEnDuda(Object error) =>
    error is! ErrorDeApi || error.estado >= 500 || error.estado == 408;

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
