import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/errores.dart';
import '../textos_del_aporte.dart';
import 'obligacion_abierta.dart';
import 'saldo_para_la_cuota.dart';
import 'situacion_del_aporte.dart' show montoEnCero;

/// AP-CU21-07 (NO_VERIFICABLE) es pasajero: `grupos` no contestó. Se puede reintentar.
const _pasajeros = {'AP-CU21-07'};

/// R3-12: un 4xx de regla (422/403/404…) no se arregla reintentando: la pantalla lo explica
/// y NO ofrece «Volver a intentar».
bool esRechazoDeRegla(Object? error) =>
    error is ErrorDeApi &&
    error.estado >= 400 &&
    error.estado < 500 &&
    !_pasajeros.contains(error.codigo);

/// Rechazos tras los que esta cuota ya no se puede pagar desde acá (R3-12): no vigente,
/// período cerrado, ajena o sin permiso.
bool bloqueaLaCuota(Object? error) =>
    error is ErrorDeApi &&
    (const {'AP-CU21-01', 'AP-CU21-04', 'AP-CU21-06'}.contains(error.codigo) ||
        error.estado == 403);

/// Rechazos que cambian lo que la app sabe de la cuota: se vuelve a leer del servidor.
bool invalidaLaCuota(Object? error) =>
    error is ErrorDeApi &&
    const {
      'AP-CU21-01',
      'AP-CU21-02',
      'AP-CU21-04',
      'AP-CU21-18',
    }.contains(error.codigo);

/// Por qué el botón de pagar está apagado, o `null` si se puede pagar.
String? motivoParaNoPagar({
  required AsyncValue<ObligacionAbierta> cuota,
  required Object? errorDelPago,
  required SaldoParaLaCuota? saldo,
}) {
  final c = cuota.value;
  if (c != null && c.pagada) return TextosDelAporte.yaPagaste;
  if (c != null && c.pagoEnProceso) return TextosDelAporte.enProceso;
  if (bloqueaLaCuota(errorDelPago)) return TextosDelAporte.noAdmitePago;
  final deLaCuota = switch (cuota) {
    AsyncData(value: final o) when !o.admitePago =>
      TextosDelAporte.noAdmitePago,
    AsyncData(value: final o) when montoEnCero(o.pendiente.monto) =>
      TextosDelAporte.sinMontoPendiente,
    AsyncData() => null,
    AsyncError(error: LecturaDeCuotaNoDisponible()) =>
      TextosDelAporte.sinLectura,
    AsyncError(error: CuotaNoEncontrada()) => TextosDelAporte.noEncontrada,
    AsyncError() => TextosDelAporte.noSeLeyo,
    _ => TextosDelAporte.buscando,
  };
  if (deLaCuota != null) return deLaCuota;
  return saldo is SaldoNoAlcanza ? TextosDelAporte.noTeAlcanza : null;
}
