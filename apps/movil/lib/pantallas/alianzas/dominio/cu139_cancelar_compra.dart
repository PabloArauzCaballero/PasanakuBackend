import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/cu13_consultar_saldo.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import 'errores_de_la_tienda.dart';
import 'mis_compras.dart';

/// CU-139 · cancelar una compra propia mientras la plata está apartada
/// (`POST /publicidad/compras/{id}/cancelacion`). La plata vuelve al saldo.
///
/// Misma política que la compra: una clave de idempotencia por intento, que se conserva si la red
/// falla (el reintento no cancela dos veces) y se libera ante un rechazo; y un solo pedido en
/// curso. Un rechazo suele querer decir que el comercio ya confirmó: se vuelve a pedir la lista
/// para mostrar el estado real.
class CancelarCompra extends AsyncNotifier<SalidaCompra?> {
  CancelarCompra(this.compraId);
  final String compraId;

  String get _formulario => 'cu139-cancelar-$compraId';

  @override
  Future<SalidaCompra?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> enviar() async {
    if (state.isLoading) return;
    state = const AsyncLoading<SalidaCompra?>();
    final claves = ref.read(idempotenciaProvider.notifier);
    try {
      final r = await DefaultApi(ref.read(dioProvider)).cancelarCompra(
        compraId: compraId,
        idempotencyKey: claves.claveDe(_formulario),
      );
      claves.cerrar(_formulario);
      state = AsyncData(r.data);
      ref
        ..invalidate(misComprasProvider)
        ..invalidate(saldoProvider);
    } catch (e) {
      claves.trasElFallo(_formulario, e);
      state = AsyncError(errorDeLaTienda(e), StackTrace.current);
      // El servidor contestó: puede que ya se haya entregado. Que se vea cómo está.
      if (errorDeDominio(e) is ErrorDeApi) ref.invalidate(misComprasProvider);
    }
  }
}

final cancelarCompraProvider = AsyncNotifierProvider.autoDispose
    .family<CancelarCompra, SalidaCompra?, String>(CancelarCompra.new);
