import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'cu11_segundo_factor_de_retiro.dart';
import 'operacion_a_confirmar.dart';

export 'cu11_estado_del_segundo_factor.dart';
export 'operacion_a_confirmar.dart';

/// El segundo factor de cualquier [OperacionAConfirmar]: el mecanismo del retiro, con el
/// propósito y la clave que trae la operación. Lo usa `confirmarOperacion`.
class SegundoFactorDeOperacion extends SegundoFactorDeRetiro {
  SegundoFactorDeOperacion(this._operacion);
  final OperacionAConfirmar _operacion;

  @override
  PropositoDeConfirmacion get proposito => _operacion.proposito;

  @override
  String get moneda => _operacion.moneda;

  @override
  String formularioDeEsteDesafio(String cuentaId) =>
      'desafio-${_operacion.claveIdempotencia}';

  @override
  String claveDeLaOperacion(String cuentaId, String contenido) =>
      _operacion.claveIdempotencia;

  Future<void> abrirDesafio() => abrir(
    cuentaId: _operacion.cuentaBilleteraId,
    monto: _operacion.monto,
    instrumentoDestinoId: _operacion.instrumentoDestinoId,
  );
}

/// Se libera al cerrar la hoja: ni el código ni la evidencia le sobreviven.
final segundoFactorDeOperacionProvider = NotifierProvider.autoDispose
    .family<
      SegundoFactorDeOperacion,
      EstadoDelSegundoFactor,
      OperacionAConfirmar
    >(SegundoFactorDeOperacion.new);
