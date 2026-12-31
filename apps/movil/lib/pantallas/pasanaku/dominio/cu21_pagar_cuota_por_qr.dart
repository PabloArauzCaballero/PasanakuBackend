import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import '../aporte/dominio/proveedores_de_obligaciones.dart';

/// La orden sigue esperando el pago y trae el QR para mostrar.
bool sePuedePagar(OrdenDeCobroDeCuota o) =>
    o.contenidoQr != null &&
    const {
      OrdenDeCobroDeCuotaEstadoEnum.GENERADA,
      OrdenDeCobroDeCuotaEstadoEnum.ENTREGADA,
      OrdenDeCobroDeCuotaEstadoEnum.ESCANEADA,
    }.contains(o.estado);

/// CU-21 · el QR externo de la cuota. No mueve plata y la app no dicta nada: el importe y la
/// vigencia son del servidor. Mientras la orden sirve se conserva la clave, así que volver a
/// preguntar trae la MISMA orden y su estado; cuando ya no sirve, la clave se libera y
/// [pedirOtro] emite una nueva. Una orden PAGADA libera la clave al llegar: si la cuota todavía
/// debe (un recargo posterior al QR), lo que falta se pide con otra.
class CuotaPorQr extends AsyncNotifier<OrdenDeCobroDeCuota> {
  CuotaPorQr(this.obligacionId);
  final String obligacionId;

  String get _formulario => 'cu21-cuota-por-qr-$obligacionId';

  @override
  Future<OrdenDeCobroDeCuota> build() async {
    ref.watch(generacionDeSesionProvider);
    // Recién después de construirse se puede tocar otro proveedor.
    await Future<void>.value();
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final clave = idempotencia.claveDe(_formulario);
    try {
      final r = await DefaultApi(ref.read(dioProvider))
          .emitirOrdenDeCobroDeCuota(
            obligacionId: obligacionId,
            idempotencyKey: clave,
            body: const <String, Object?>{},
          );
      final orden = r.data!;
      if (orden.estado == OrdenDeCobroDeCuotaEstadoEnum.PAGADA) {
        idempotencia.cerrar(_formulario, clave: clave);
      }
      return orden;
    } catch (e) {
      final error = errorDeDominio(e);
      // Un rechazo de regla no emitió nada con esta clave: el próximo pedido es otro.
      if (error is ErrorDeApi && error.estado == 422) {
        idempotencia.cerrar(_formulario, clave: clave);
      }
      throw error;
    }
  }

  /// Pregunta cómo quedó ESTA orden. Ya PAGADA no se vuelve a pedir (saldría una orden nueva
  /// sin que la persona la pida): se relee lo que la cuota todavía debe.
  void refrescar() {
    if (state case AsyncData(
      :final value,
    ) when value.estado == OrdenDeCobroDeCuotaEstadoEnum.PAGADA) {
      ref.invalidate(saldoTrasElPagoProvider);
      return;
    }
    ref.invalidateSelf();
  }

  void pedirOtro() {
    ref.read(idempotenciaProvider.notifier).cerrar(_formulario);
    ref.invalidateSelf(asReload: true);
  }
}

final cuotaPorQrProvider = AsyncNotifierProvider.autoDispose
    .family<CuotaPorQr, OrdenDeCobroDeCuota, String>(CuotaPorQr.new);
