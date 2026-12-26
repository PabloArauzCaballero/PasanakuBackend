/// Qué acto autoriza el código. Cada uno tiene su `proposito` en `POST /sesiones/desafios`
/// (identidad 2.7.0): el código de un pago no sirve para un retiro.
enum PropositoDeConfirmacion {
  retiro('RETIRO'),
  pagoQr('PAGO_QR'),
  transferencia('TRANSFERENCIA'),
  compra('COMPRA'),
  pagoCuota('PAGO_CUOTA'),
  cuentaDestino('CUENTA_DESTINO');

  const PropositoDeConfirmacion(this.codigo);
  final String codigo;

  /// Elegir dónde se cobra también se confirma, pero no hay un importe que mostrar.
  bool get muevePlata => this != cuentaDestino;
}

/// Una operación con plata y todo lo que la identifica: el código se liga a estos datos y no
/// vale para otra. La [claveIdempotencia] es la misma con que después se manda la operación.
class OperacionAConfirmar {
  const OperacionAConfirmar({
    required this.proposito,
    required this.cuentaBilleteraId,
    required this.instrumentoDestinoId,
    required this.monto,
    required this.moneda,
    required this.claveIdempotencia,
  });

  final PropositoDeConfirmacion proposito;
  final String cuentaBilleteraId;

  /// El destino como lo nombra el servidor (`destinoDeConfirmacion`).
  final String instrumentoDestinoId;

  /// Con dos decimales exactos, `45.00`.
  final String monto;
  final String moneda;
  final String claveIdempotencia;

  List<Object> get _campos => [
    proposito,
    cuentaBilleteraId,
    instrumentoDestinoId,
    monto,
    moneda,
    claveIdempotencia,
  ];

  @override
  bool operator ==(Object other) =>
      other is OperacionAConfirmar &&
      _campos.indexed.every((c) => c.$2 == other._campos[c.$1]);

  @override
  int get hashCode => Object.hashAll(_campos);
}
