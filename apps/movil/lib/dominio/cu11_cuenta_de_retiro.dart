import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/sesion.dart';

/// Estado de verificación del instrumento de destino (`instrumento_fondeo.estado_verificacion`).
enum EstadoDeInstrumento { pendiente, verificado, rechazado, vencido }

/// H6.S1.M3 · la cuenta a la que va un retiro, SOLO enmascarada (R-SEG-01, regla 90.1.8).
class CuentaDeRetiro {
  const CuentaDeRetiro({
    required this.instrumentoId,
    required this.entidadFinanciera,
    required this.enmascarado,
    required this.estado,
    this.bloqueadoHasta,
  });
  final String instrumentoId;
  final String entidadFinanciera;
  final String enmascarado;
  final EstadoDeInstrumento estado;

  /// Fin del enfriamiento tras registrar o cambiar la cuenta (regla 91.3.3). Lo guarda el
  /// servidor; la app solo lo muestra, el que rechaza es `INSTRUMENTO_EN_ENFRIAMIENTO`.
  final DateTime? bloqueadoHasta;
}

/// El contrato que la pantalla consume: «¿cuál es mi cuenta de retiro?». **Hueco declarado
/// (regla 65):** el servicio `nucleo-financiero` busca el destino en `instrumento_fondeo`
/// pero ninguna ruta lo lista para un participante (solo existe `CuentaBancariaDeSocio`), y la
/// cuenta de CU-18 vive en `entregas` con otro identificador. Hasta que exista esa ruta el
/// puerto real devuelve `null` y la pantalla conserva el campo del identificador.
abstract interface class PuertoCuentaDeRetiro {
  Future<CuentaDeRetiro?> actual();
}

/// Puerto de producción mientras no haya contrato: no inventa una cuenta.
class PuertoCuentaDeRetiroSinContrato implements PuertoCuentaDeRetiro {
  const PuertoCuentaDeRetiroSinContrato();
  @override
  Future<CuentaDeRetiro?> actual() async => null;
}

final puertoCuentaDeRetiroProvider = Provider<PuertoCuentaDeRetiro>(
  (ref) => const PuertoCuentaDeRetiroSinContrato(),
);

/// Se recarga al cambiar de sesión: la cuenta de una persona no se queda para la siguiente.
final cuentaDeRetiroProvider = FutureProvider.autoDispose<CuentaDeRetiro?>((
  ref,
) {
  ref.watch(generacionDeSesionProvider);
  return ref.watch(puertoCuentaDeRetiroProvider).actual();
});
