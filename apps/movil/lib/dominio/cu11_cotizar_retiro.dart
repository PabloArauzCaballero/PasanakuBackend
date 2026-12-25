import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/idempotencia.dart';
import '../proveedores/sesion.dart';
import 'cliente.dart';
import 'cu11_estado_del_segundo_factor.dart' show montoConDosDecimales;
import 'cu11_retirar_saldo.dart';

/// Cuánto le llega a la persona si retira ese monto a esa cuenta, según el servidor.
class CotizacionDeRetiro {
  const CotizacionDeRetiro({required this.contenido, required this.cotizacion});

  /// `monto|destino`: si cambia cualquiera de los dos, esta cotización ya no vale.
  final String contenido;
  final SalidaCotizacionOperacion cotizacion;

  /// `null` si el retiro es gratuito: el servidor rechaza una cotización citada de más.
  String? get cotizacionId =>
      cotizacion.gratuita ? null : cotizacion.cotizacionId;
}

/// CU-11 · el costo del retiro ANTES de confirmarlo (CU-30, `cotizarOperacion`). El servidor
/// exige haberlo mostrado (`AP-CU11-10`). Va con la MISMA clave de idempotencia que después
/// llevan el desafío y el retiro: la cotización queda atada a este retiro y a ningún otro.
class CotizarRetiro extends AsyncNotifier<CotizacionDeRetiro?> {
  @override
  Future<CotizacionDeRetiro?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> cotizar({
    required String cuentaId,
    required String monto,
    required String instrumentoDestinoId,
  }) async {
    final exacto = montoConDosDecimales(monto);
    if (state.isLoading || exacto == null) return;
    state = const AsyncLoading<CotizacionDeRetiro?>();
    final contenido = RetirarSaldo.contenidoDe(exacto, instrumentoDestinoId);
    final clave = ref
        .read(idempotenciaProvider.notifier)
        .claveDe(RetirarSaldo.formularioId(cuentaId), contenido: contenido);
    try {
      final r = await DefaultApi(ref.read(dioProvider)).cotizarOperacion(
        idempotencyKey: clave,
        entradaCotizacionOperacion: EntradaCotizacionOperacion(
          operacion: EntradaCotizacionOperacionOperacionEnum.RETIRO,
          cuentaBilleteraId: cuentaId,
          monto: Importe(monto: exacto, moneda: ImporteMonedaEnum.BOB),
        ),
      );
      if (!ref.mounted) return;
      state = AsyncData(
        CotizacionDeRetiro(contenido: contenido, cotizacion: r.data!),
      );
    } catch (e) {
      if (!ref.mounted) return;
      state = AsyncError(errorDeDominio(e), StackTrace.current);
    }
  }
}

final cotizarRetiroProvider =
    AsyncNotifierProvider.autoDispose<CotizarRetiro, CotizacionDeRetiro?>(
      CotizarRetiro.new,
    );
