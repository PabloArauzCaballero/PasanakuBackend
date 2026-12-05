import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import 'errores_de_la_tienda.dart';

/// CU-141 · calificar una compra entregada (`POST /publicidad/compras/{id}/resena`).
///
/// Una clave de idempotencia por **intento**, nombrada con lo que se manda: si la red falla y
/// la persona reintenta lo mismo, el servidor devuelve la misma reseña (no publica dos). Un
/// rechazo (4xx) libera la clave; un timeout o un 5xx la conserva. Mientras se envía no se
/// manda otra (doble envío bloqueado aquí y en el botón). El error queda en el estado y la
/// hoja conserva lo escrito.
class CalificarCompra extends AsyncNotifier<ResenaPublica?> {
  CalificarCompra(this.compraId);
  final String compraId;

  String get _formulario => 'cu141-calificar-$compraId';

  @override
  Future<ResenaPublica?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> enviar({
    required int estrellasProducto,
    required int estrellasSocio,
    required String texto,
  }) async {
    if (state.isLoading) return;
    state = const AsyncLoading<ResenaPublica?>();
    final claves = ref.read(idempotenciaProvider.notifier);
    final limpio = texto.trim();
    try {
      final r = await DefaultApi(ref.read(dioProvider)).calificarCompra(
        compraId: compraId,
        idempotencyKey: claves.claveDe(
          _formulario,
          contenido: '$estrellasProducto|$estrellasSocio|$limpio',
        ),
        entradaResena: EntradaResena(
          estrellasProducto: estrellasProducto,
          estrellasSocio: estrellasSocio,
          texto: limpio.isEmpty ? null : limpio,
        ),
      );
      claves.cerrar(_formulario);
      state = AsyncData(r.data);
    } catch (e) {
      claves.trasElFallo(_formulario, e);
      state = AsyncError(errorDeLaTienda(e), StackTrace.current);
    }
  }
}

final calificarCompraProvider = AsyncNotifierProvider.autoDispose
    .family<CalificarCompra, ResenaPublica?, String>(CalificarCompra.new);
