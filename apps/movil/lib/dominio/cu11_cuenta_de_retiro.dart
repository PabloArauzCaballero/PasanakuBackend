import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../pantallas/pasanaku/cobro/dominio/mi_cobro.dart';
import '../pantallas/pasanaku/cobro/dominio/proveedores_del_cobro.dart';

/// Estado de verificación de la cuenta de destino.
enum EstadoDeInstrumento { pendiente, enRevision, verificado, rechazado }

/// H6.S1.M3 · la cuenta a la que va un retiro, SOLO enmascarada (R-SEG-01, regla 90.1.8).
class CuentaDeRetiro {
  const CuentaDeRetiro({
    required this.instrumentoId,
    required this.entidadFinanciera,
    required this.enmascarado,
    required this.estado,
    this.bloqueadoHasta,
  });

  factory CuentaDeRetiro.desde(CuentaDestino c) => CuentaDeRetiro(
    instrumentoId: c.cuentaId,
    entidadFinanciera: c.entidadFinanciera ?? '',
    enmascarado: c.numeroEnmascarado,
    estado: switch (c.estado) {
      EstadoDeCuenta.pendiente => EstadoDeInstrumento.pendiente,
      EstadoDeCuenta.enRevision => EstadoDeInstrumento.enRevision,
      EstadoDeCuenta.verificada => EstadoDeInstrumento.verificado,
      EstadoDeCuenta.rechazada => EstadoDeInstrumento.rechazado,
    },
    bloqueadoHasta: c.disponibleDesde,
  );

  /// Lo que viaja como `instrumentoDestinoId`. Nunca se muestra ni se pide.
  final String instrumentoId;
  final String entidadFinanciera;
  final String enmascarado;
  final EstadoDeInstrumento estado;

  /// Fin del enfriamiento tras registrar o cambiar la cuenta (regla 91.3.3). Lo guarda el
  /// servidor, y es él quien rechaza (`AP-CU11-03`); la app avisa antes de pedir el código.
  final DateTime? bloqueadoHasta;

  bool enEnfriamiento(DateTime ahora) =>
      bloqueadoHasta?.isAfter(ahora) ?? false;
}

/// A qué cuenta se retira: **la misma donde la persona cobra** (`GET /cuentas-bancarias/mia`).
/// Es lo que fija `nucleo-financiero` 2.2.0: `instrumentoDestinoId` es esa `cuentaId` y rechaza
/// cualquier otra. SUPUESTO SIN CONFIRMAR con el usuario (ambigüedad A1 del plan E2).
/// `null` = todavía no registró ninguna. Se recarga al cambiar de sesión.
final cuentaDeRetiroProvider = FutureProvider.autoDispose<CuentaDeRetiro?>((
  ref,
) async {
  final cuenta = (await ref.watch(miCuentaDeCobroProvider.future)).cuenta;
  return cuenta == null ? null : CuentaDeRetiro.desde(cuenta);
});
