import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import '../../../dominio/duda_anterior.dart' show margenDeUnPedidoEnCamino;
import '../../../dominio/operacion_sin_respuesta.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';

/// El servidor dijo que ese pago no se hizo y que ya no se va a hacer.
class PagoQueNoSalio implements Exception {
  const PagoQueNoSalio();
}

/// CU-21 · pagar la cuota con el saldo de la billetera (F1.L1.M11, P-06).
///
/// La app no dicta nada del cobro: el monto es el pendiente que el servidor lee de la
/// obligación, el canal es el saldo y la referencia la fija el servidor. Por eso la
/// petición no lleva campos (`{}`), solo la clave de idempotencia: 201 cobró, 200 es la
/// respuesta de un reintento con la misma clave (no un cobro doble).
///
/// Sin respuesta queda EN DUDA ([ErrorEnDuda]) y se conserva la clave: [comprobar] resuelve ESE pago.
class PagarCuotaConSaldo extends AsyncNotifier<SalidaCobro?> {
  PagarCuotaConSaldo(this.obligacionId);
  final String obligacionId;

  String get _formularioId => 'cu21-pagar-con-saldo-$obligacionId';

  DateTime? _ultimoEnvio;

  @override
  Future<SalidaCobro?> build() async {
    ref.watch(generacionDeSesionProvider);
    _ultimoEnvio = null;
    return null;
  }

  Future<void> pagar() async {
    if (state.isLoading) return; // el botón ya está bloqueado; refuerzo
    await _mandar(yaEnDuda: state.error is ErrorEnDuda);
  }

  /// ¿Salió el pago que quedó en duda? Mientras puede seguir en camino se repite tal cual: es el mismo y no
  /// se cobra dos veces. Después se le pregunta al servidor, que si no lo hizo ya no lo hace.
  Future<void> comprobar() async {
    if (state.isLoading || state.error is! ErrorEnDuda) return;
    final ultimo = _ultimoEnvio;
    if (ultimo == null ||
        ref.read(ahoraProvider)().difference(ultimo) <
            margenDeUnPedidoEnCamino) {
      return _mandar(yaEnDuda: true);
    }
    state = const AsyncLoading<SalidaCobro?>();
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final clave = idempotencia.claveDe(_formularioId);
    try {
      final r = await DefaultApi(ref.read(dioProvider))
          .cerrarClaveDePagoDeCuota(
            obligacionId: obligacionId,
            idempotencyKey: clave,
          );
      final cierre = r.data!;
      if (cierre.resultado == CierreDeClaveDePagoResultadoEnum.HECHA &&
          cierre.estadoPago != SalidaCobroEstadoPagoEnum.RECHAZADO.value) {
        // Ya existe: repetirlo solo trae su comprobante.
        return _mandar(yaEnDuda: true);
      }
      idempotencia.cerrar(_formularioId, clave: clave);
      state = AsyncError(const PagoQueNoSalio(), StackTrace.current);
    } catch (e) {
      // Lo que falló fue la pregunta: del pago no dice nada.
      state = AsyncError(ErrorEnDuda(errorDeDominio(e)), StackTrace.current);
    }
  }

  Future<void> _mandar({required bool yaEnDuda}) async {
    state = const AsyncLoading<SalidaCobro?>();
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final clave = idempotencia.claveDe(_formularioId);
    _ultimoEnvio = ref.read(ahoraProvider)();
    try {
      // El cliente generado serializa siempre el cuerpo (sin él viajaría el literal
      // `null`); el contrato acepta «ausente o {}», y {} es el caso que valida el esquema.
      final r = await DefaultApi(ref.read(dioProvider)).pagarCuotaConSaldo(
        obligacionId: obligacionId,
        idempotencyKey: clave,
        body: const <String, Object?>{},
      );
      idempotencia.cerrar(_formularioId);
      state = AsyncData(r.data);
    } catch (e) {
      // F1.L6.M12: un 4xx libera la clave; un timeout o un 5xx la conserva.
      idempotencia.trasElFallo(_formularioId, e);
      state = AsyncError(
        errorDeOperacion(e, yaEnDuda: yaEnDuda),
        StackTrace.current,
      );
    }
  }
}

final pagarCuotaConSaldoProvider =
    AsyncNotifierProvider.family<PagarCuotaConSaldo, SalidaCobro?, String>(
      PagarCuotaConSaldo.new,
    );
