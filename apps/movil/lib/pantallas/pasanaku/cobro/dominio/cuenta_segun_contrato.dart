import 'package:aportaya_cliente_entregas/aportaya_cliente_entregas.dart' as e;

import '../../../../dominio/operacion_a_confirmar.dart';
import 'puerto_del_cobro.dart';

/// Lo que se escribió, como lo pide `EntradaRegistroCuenta`. Preparar y registrar mandan lo
/// mismo: el código queda ligado a ESTA cuenta.
e.EntradaRegistroCuenta registroDesde(
  DatosDeCuenta d, {
  String? evidenciaMfa,
}) => e.EntradaRegistroCuenta(
  tipoCuenta: switch (d.tipo) {
    TipoDeCuenta.ahorro => e.EntradaRegistroCuentaTipoCuentaEnum.AHORRO,
    TipoDeCuenta.corriente => e.EntradaRegistroCuentaTipoCuentaEnum.CORRIENTE,
    TipoDeCuenta.billetera => e.EntradaRegistroCuentaTipoCuentaEnum.BILLETERA,
  },
  entidadFinanciera: d.entidadFinanciera.trim(),
  numeroCuenta: d.numeroCuenta.replaceAll(RegExp(r'\s'), ''),
  titularNombre: d.titularNombre.trim(),
  titularDocumento: d.titularDocumento.trim(),
  moneda: d.moneda == 'USD'
      ? e.EntradaRegistroCuentaMonedaEnum.USD
      : e.EntradaRegistroCuentaMonedaEnum.BOB,
  evidenciaMfa: evidenciaMfa,
);

/// Un propósito que esta versión no conoce no se adivina: falla y no se confirma nada.
CuentaPorConfirmar cuentaPorConfirmarDesde(e.CuentaPorConfirmar c) =>
    CuentaPorConfirmar(
      numeroEnmascarado: c.numeroEnmascarado,
      entidadFinanciera: c.entidadFinanciera,
      hayQueConfirmar: c.hayQueConfirmar,
      operacion: OperacionAConfirmar(
        proposito: PropositoDeConfirmacion.values.firstWhere(
          (p) => p.codigo == c.proposito,
        ),
        cuentaBilleteraId: c.ligadura.cuentaBilleteraId,
        instrumentoDestinoId: c.ligadura.instrumentoDestinoId,
        monto: c.ligadura.monto,
        moneda: c.ligadura.moneda,
        claveIdempotencia: c.ligadura.claveIdempotencia,
      ),
    );
