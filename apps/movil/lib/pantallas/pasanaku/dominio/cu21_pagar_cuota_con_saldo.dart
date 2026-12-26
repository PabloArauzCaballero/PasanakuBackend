import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart'
    hide Importe;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/operacion_a_confirmar.dart';
import '../../../dominio/operacion_sin_respuesta.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import '../cobro/dominio/mi_cobro.dart' show Importe;

/// CU-21 · pagar la cuota con el saldo de la billetera (F1.L1.M11, P-06), confirmada siempre con el
/// segundo factor (aportes 5.1.0).
///
/// La app no dicta nada del cobro: el monto es el pendiente que el servidor lee de la obligación y
/// el canal es el saldo. El cuerpo lleva solo la confirmación, ligada a esta cuota, a este importe y
/// a esta clave: si el pendiente cambió, el servidor lo rechaza y no cobra.
///
/// Sin respuesta, repetir es el MISMO pago: misma clave y misma evidencia, sin otro código. La
/// evidencia vive solo en memoria.
class PagarCuotaConSaldo extends AsyncNotifier<SalidaCobro?> {
  PagarCuotaConSaldo(this.obligacionId);
  final String obligacionId;

  String get _formularioId => 'cu21-pagar-con-saldo-$obligacionId';

  ({OperacionAConfirmar que, String evidencia})? _enDuda;
  bool _ocupado = false;

  @override
  Future<SalidaCobro?> build() async {
    ref.watch(generacionDeSesionProvider);
    _enDuda = null;
    return null;
  }

  /// [cuentaId] y [confirmar] devuelven `null` cuando no hay con qué seguir: no se manda nada.
  Future<void> pagar({
    required Importe pendiente,
    required Future<String?> Function() cuentaId,
    required Future<String?> Function(OperacionAConfirmar) confirmar,
  }) async {
    if (_ocupado) return; // el botón ya está bloqueado; refuerzo
    _ocupado = true;
    final anterior = _enDuda;
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    try {
      final confirmada =
          anterior ?? await _confirmada(pendiente, cuentaId, confirmar);
      if (!ref.mounted) return;
      if (confirmada == null) return;
      state = const AsyncLoading<SalidaCobro?>();
      _enDuda = confirmada;
      final r = await DefaultApi(ref.read(dioProvider)).pagarCuotaConSaldo(
        obligacionId: obligacionId,
        idempotencyKey: confirmada.que.claveIdempotencia,
        entradaPagoConSaldo: EntradaPagoConSaldo(
          cuentaBilleteraId: confirmada.que.cuentaBilleteraId,
          evidenciaMfa: confirmada.evidencia,
        ),
      );
      idempotencia.cerrar(_formularioId);
      _enDuda = null;
      if (ref.mounted) state = AsyncData(r.data);
    } catch (e) {
      // F1.L6.M12: un rechazo del contrato libera la clave; un timeout o un 5xx la conserva.
      idempotencia.trasElFallo(_formularioId, e);
      final error = _enDuda == null
          ? errorDeDominio(e)
          : errorDeOperacion(e, yaEnDuda: anterior != null);
      if (error is! ErrorEnDuda) _enDuda = null;
      if (ref.mounted) state = AsyncError(error, StackTrace.current);
    } finally {
      _ocupado = false;
    }
  }

  Future<({OperacionAConfirmar que, String evidencia})?> _confirmada(
    Importe pendiente,
    Future<String?> Function() cuentaId,
    Future<String?> Function(OperacionAConfirmar) confirmar,
  ) async {
    final cuenta = await cuentaId();
    if (cuenta == null || !ref.mounted) return null;
    final que = OperacionAConfirmar(
      proposito: PropositoDeConfirmacion.pagoCuota,
      cuentaBilleteraId: cuenta,
      instrumentoDestinoId: obligacionId,
      monto: pendiente.monto,
      moneda: pendiente.moneda,
      // Con otro pendiente es otro pago.
      claveIdempotencia: ref
          .read(idempotenciaProvider.notifier)
          .claveDe(
            _formularioId,
            contenido: '$cuenta|${pendiente.monto}|${pendiente.moneda}',
          ),
    );
    final evidencia = await confirmar(que);
    return evidencia == null ? null : (que: que, evidencia: evidencia);
  }
}

final pagarCuotaConSaldoProvider =
    AsyncNotifierProvider.family<PagarCuotaConSaldo, SalidaCobro?, String>(
      PagarCuotaConSaldo.new,
    );
