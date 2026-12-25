import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/idempotencia.dart';
import 'compra_en_duda.dart';
import 'cu139_comprar_a_aliado.dart';
import 'mis_compras.dart';

/// Antes de mostrar «Mis compras»: las trae y recién ahí cierra la compra en duda de esa oferta,
/// porque la persona va a ver si se hizo. Comprar de nuevo después es, a propósito, otra compra.
///
/// Si no se pudieron traer, la compra sigue sin terminar o recién se mandó y puede estar viajando,
/// la duda se conserva: con otra clave podría pagar dos veces.
Future<void> revisarLaCompraEnDuda(WidgetRef ref, String publicacionId) async {
  final claves = ref.read(idempotenciaProvider.notifier);
  final enDuda = ref.read(comprasEnDudaProvider);
  // Nadie más mira la lista desde la hoja: sin esto se descarta antes de llegar.
  final escucha = ref.listenManual(misComprasProvider, (_, _) {});
  try {
    // Antes de traerlas: lo que cuenta es lo que podía faltar en la lista.
    final recien = await enDuda.recienMandada(publicacionId);
    ref.invalidate(misComprasProvider);
    final compras = await ref.read(misComprasProvider.future);
    final sinTerminar = compras.items.any(
      (c) =>
          c.base.publicacionId == publicacionId &&
          c.estado == MiCompraEstadoEnum.PENDIENTE_RETENCION,
    );
    if (sinTerminar || recien) return;
    claves.cerrar(ComprarAAliado.formularioDe(publicacionId));
    await enDuda.borrar(publicacionId);
  } catch (_) {
    // La pantalla de «Mis compras» dice que no se pudo y deja reintentar.
  } finally {
    escucha.close();
  }
}

/// Si este teléfono todavía puede retomar la compra de esa oferta con su misma clave.
final compraRetomableProvider = FutureProvider.autoDispose.family<bool, String>(
  (ref, publicacionId) async =>
      await ref.watch(comprasEnDudaProvider).leer(publicacionId) != null,
);
