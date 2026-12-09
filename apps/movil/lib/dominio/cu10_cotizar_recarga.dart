import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/cliente.dart';
import '../proveedores/idempotencia.dart';
import '../proveedores/sesion.dart';
import 'cu10_recargar_saldo.dart';

/// CU-10 · el precio de la recarga ANTES de aceptarla (CU-30, `cotizarOperacion`). No mueve
/// nada. La clave de idempotencia es la MISMA que después lleva la solicitud
/// (`RecargarSaldo`): comparten `formularioId` y contenido, así que la cotización queda
/// atada a ese importe. El precio lo fija `tarifas`: la app no calcula comisión ni impuesto.
class CotizarRecarga extends AsyncNotifier<CotizacionDeRecarga?> {
  @override
  Future<CotizacionDeRecarga?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> cotizar({
    required String cuentaId,
    required String monto,
  }) async {
    if (state.isLoading) return;
    state = const AsyncLoading<CotizacionDeRecarga?>();
    final dio = ref.read(dioProvider);
    final clave = ref
        .read(idempotenciaProvider.notifier)
        .claveDe(
          RecargarSaldo.formularioId(cuentaId),
          contenido: RecargarSaldo.claveDeContenido(monto),
        );
    try {
      final r = await DefaultApi(dio).cotizarOperacion(
        idempotencyKey: clave,
        entradaCotizacionOperacion: EntradaCotizacionOperacion(
          operacion: EntradaCotizacionOperacionOperacionEnum.RECARGA,
          cuentaBilleteraId: cuentaId,
          monto: Importe(monto: monto, moneda: ImporteMonedaEnum.BOB),
        ),
      );
      if (!ref.mounted) return;
      state = AsyncData(CotizacionDeRecarga(monto: monto, cotizacion: r.data!));
    } catch (e) {
      if (!ref.mounted) return;
      state = AsyncError(errorDeDominio(e), StackTrace.current);
    }
  }
}

/// La cotización junto con el importe que se cotizó: si la persona cambia el importe, esta
/// cotización ya no vale y la pantalla pide otra.
class CotizacionDeRecarga {
  const CotizacionDeRecarga({required this.monto, required this.cotizacion});
  final String monto;
  final SalidaCotizacionOperacion cotizacion;

  /// `null` si la operación es gratuita: la solicitud sale sin `cotizacionId`.
  String? get cotizacionId =>
      cotizacion.gratuita ? null : cotizacion.cotizacionId;
}

final cotizarRecargaProvider =
    AsyncNotifierProvider.autoDispose<CotizarRecarga, CotizacionDeRecarga?>(
      CotizarRecarga.new,
    );
