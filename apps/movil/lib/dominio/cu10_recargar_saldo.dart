import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/cliente.dart';
import '../proveedores/idempotencia.dart';
import '../proveedores/sesion.dart';

/// CU-10 · recargar saldo (cash-in). La orden queda `PENDIENTE`: la acreditación la
/// confirma el proveedor por webhook (flujo 3 del CU); acá solo se crea la orden con
/// su clave de idempotencia, nunca se ajusta el saldo en memoria.
///
/// La clave es por intento (F1.L6.M12): cuenta + importe + medio. Reenviar lo mismo
/// (doble toque, reconexión, timeout) reusa la MISMA clave y el servidor responde sin
/// duplicar (`R-BIL-06`, invariante 7). Si el servidor rechaza (4xx) la clave se
/// libera, y corregir el importe es otro intento con otra clave.
class RecargarSaldo extends AsyncNotifier<SalidaRecarga?> {
  static String formularioId(String cuentaId) => 'cu10-recarga-$cuentaId';

  /// Lo que define «el mismo intento»: cotizar y solicitar comparten clave solo si el importe
  /// es el mismo (la cotización de un importe no vale para otro).
  static String claveDeContenido(String monto) => '$monto|$medio';

  @override
  Future<SalidaRecarga?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  /// La recarga es solo por QR del banco (flujo §4.2 del plan): ya no hay selector de medio.
  static const medio = 'QR';

  /// [cotizacionId] es el que devolvió `cotizarOperacion` con la MISMA clave (H5.S1.M5): `null`
  /// solo cuando la operación es gratuita en el tarifario. Sin él, el servidor responde
  /// `AP-CU10-06 COTIZACION_REQUERIDA`.
  Future<void> enviar({
    required String cuentaId,
    required String monto,
    String? cotizacionId,
  }) async {
    if (state.isLoading) return; // el botón ya está bloqueado; refuerzo
    state = const AsyncLoading<SalidaRecarga?>();
    final dio = ref.read(dioProvider);
    // REV-A R-A-03: el notifier de la recarga se libera al salir de la pantalla, aunque el
    // pedido siga en vuelo. La clave vive en un proveedor global: se toma ANTES del await y
    // se cierra igual; el estado de esta pantalla solo se toca si sigue montada.
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final clave = idempotencia.claveDe(
      formularioId(cuentaId),
      contenido: claveDeContenido(monto),
    );
    try {
      final r = await DefaultApi(dio).solicitarRecarga(
        idempotencyKey: clave,
        entradaRecarga: EntradaRecarga(
          cuentaBilleteraId: cuentaId,
          monto: Importe(monto: monto, moneda: ImporteMonedaEnum.BOB),
          medio: medio,
          cotizacionId: cotizacionId,
        ),
      );
      idempotencia.cerrar(formularioId(cuentaId));
      if (!ref.mounted) return;
      state = AsyncData(r.data);
    } catch (e) {
      // F1.L6.M12: un 4xx libera la clave (corregir y reenviar es otro intento);
      // un timeout o un 5xx la conserva (el reintento no duplica).
      idempotencia.trasElFallo(formularioId(cuentaId), e);
      if (!ref.mounted) return;
      state = AsyncError(errorDeDominio(e), StackTrace.current);
    }
  }
}

/// Se libera al salir de la pantalla (CORR-A H1): global, la orden anterior —ya pagada o
/// vencida— reaparecía al volver a «Recargar» con «Simular pago» otra vez y no había forma de
/// empezar una recarga nueva. La clave de idempotencia NO vive acá (`idempotenciaProvider`):
/// salir y volver con el mismo intento sin cerrar sigue reusando la misma clave.
final recargarSaldoProvider =
    AsyncNotifierProvider.autoDispose<RecargarSaldo, SalidaRecarga?>(
      RecargarSaldo.new,
    );
