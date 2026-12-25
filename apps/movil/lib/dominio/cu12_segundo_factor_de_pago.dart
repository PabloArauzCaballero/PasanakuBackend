import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart'
    show LigaduraDeRetiroMonedaEnum;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'cu11_segundo_factor_de_retiro.dart';
import 'cu12_pagar_qr.dart';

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
  String formularioDeLaOperacion(String cuentaId) =>
      PagarQr.formularioId(_pago.qrId, cuentaId);

  @override
  String formularioDeEsteDesafio(String cuentaId) =>
      'cu12-desafio-${_pago.qrId}-$cuentaId';

  @override
  LigaduraDeRetiroMonedaEnum get moneda =>
      LigaduraDeRetiroMonedaEnum.values.byName(_pago.moneda);
}

/// Se libera al salir: la evidencia de un pago no sobrevive a su pantalla.
final segundoFactorDePagoProvider = NotifierProvider.autoDispose
    .family<SegundoFactorDePago, EstadoDelSegundoFactor, PagoAConfirmar>(
      SegundoFactorDePago.new,
    );
