import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/cu13_consultar_saldo.dart';
import '../../../../dominio/cu13_cuenta_propia.dart';
import '../../cobro/dominio/mi_cobro.dart' show Importe;

/// R3-16: el saldo de la billetera frente a la cuota. Reusa los providers de la billetera
/// (`cuentaPropiaProvider` y `saldoProvider`): no hay una segunda llamada al saldo.
/// `null` = la billetera todavía no está activa (422 AP-CU13-01).
final billeteraParaPagarProvider =
    FutureProvider.autoDispose<({String cuentaId, Importe disponible})?>((
      ref,
    ) async {
      final cuenta = await ref.watch(cuentaPropiaProvider.future);
      if (cuenta == null) return null;
      final saldo = await ref.watch(saldoProvider(cuenta.cuentaId).future);
      return (
        cuentaId: cuenta.cuentaId,
        disponible: Importe(
          monto: saldo.disponible.monto,
          moneda: saldo.disponible.moneda.value,
        ),
      );
    });

/// Lo que la pantalla puede decir del saldo, sin pasar por double: la resta es en centavos.
sealed class SaldoParaLaCuota {
  const SaldoParaLaCuota();
}

class SaldoLeyendo extends SaldoParaLaCuota {
  const SaldoLeyendo();
}

class SaldoNoLeido extends SaldoParaLaCuota {
  const SaldoNoLeido();
}

class BilleteraInactiva extends SaldoParaLaCuota {
  const BilleteraInactiva();
}

class SaldoEnOtraMoneda extends SaldoParaLaCuota {
  const SaldoEnOtraMoneda(this.disponible);
  final Importe disponible;
}

class SaldoAlcanza extends SaldoParaLaCuota {
  const SaldoAlcanza(this.disponible, this.resto);
  final Importe disponible;
  final Importe resto;
}

class SaldoNoAlcanza extends SaldoParaLaCuota {
  const SaldoNoAlcanza(this.disponible, this.falta, this.cuentaId);
  final Importe disponible;
  final Importe falta;
  final String cuentaId;
}

SaldoParaLaCuota saldoParaLaCuota(
  AsyncValue<({String cuentaId, Importe disponible})?> billetera,
  Importe pendiente,
) {
  return switch (billetera) {
    AsyncData(value: null) => const BilleteraInactiva(),
    AsyncData(value: final b?) => _comparar(
      b.cuentaId,
      b.disponible,
      pendiente,
    ),
    AsyncError() => const SaldoNoLeido(),
    _ => const SaldoLeyendo(),
  };
}

SaldoParaLaCuota _comparar(String cuentaId, Importe disponible, Importe cuota) {
  if (disponible.moneda != cuota.moneda) return SaldoEnOtraMoneda(disponible);
  final int resto;
  try {
    resto = centavosDe(disponible.monto) - centavosDe(cuota.monto);
  } on FormatException {
    return const SaldoNoLeido();
  }
  final moneda = cuota.moneda;
  if (resto >= 0) {
    return SaldoAlcanza(
      disponible,
      Importe(monto: montoDesdeCentavos(resto), moneda: moneda),
    );
  }
  return SaldoNoAlcanza(
    disponible,
    Importe(monto: montoDesdeCentavos(-resto), moneda: moneda),
    cuentaId,
  );
}
