import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/idempotencia.dart';
import 'cu11_segundo_factor_de_retiro.dart';
import 'cu12_pagar_qr.dart';
import 'operacion_a_confirmar.dart';

export 'cu11_estado_del_segundo_factor.dart';

/// De qué pago es el código: el QR y su moneda.
typedef PagoAConfirmar = ({String qrId, String moneda});

/// CU-12 · el segundo factor de un pago por QR (nucleo-financiero 3.0.0, decisión del usuario:
/// siempre). Es el mismo camino del retiro; el «instrumento de destino» es el
/// `destinoDeConfirmacion` que devolvió `leerQr`, y la clave ligada es la del pago.
class SegundoFactorDePago extends SegundoFactorDeRetiro {
  SegundoFactorDePago(this._pago);
  final PagoAConfirmar _pago;

  @override
  PropositoDeConfirmacion get proposito => PropositoDeConfirmacion.pagoQr;

  @override
  String get moneda => _pago.moneda;

  @override
  String formularioDeEsteDesafio(String cuentaId) =>
      'cu12-desafio-${_pago.qrId}-$cuentaId';

  @override
  String claveDeLaOperacion(String cuentaId, String contenido) => ref
      .read(idempotenciaProvider.notifier)
      .claveDe(
        PagarQr.formularioId(_pago.qrId, cuentaId),
        contenido: contenido,
      );
}

/// Se libera al salir: la evidencia de un pago no sobrevive a su pantalla.
final segundoFactorDePagoProvider = NotifierProvider.autoDispose
    .family<SegundoFactorDePago, EstadoDelSegundoFactor, PagoAConfirmar>(
      SegundoFactorDePago.new,
    );
