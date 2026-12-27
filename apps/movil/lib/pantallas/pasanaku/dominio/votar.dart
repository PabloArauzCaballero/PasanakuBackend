import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';

/// CU-63 · guarda el voto. Una clave por votación y elección: reintentar después de un corte no
/// vota dos veces.
class Votar extends AsyncNotifier<void> {
  @override
  Future<void> build() async {
    ref.watch(generacionDeSesionProvider);
  }

  /// `true` si el servidor lo guardó.
  Future<bool> votar(String acuerdoId, EntradaVotoVotoEnum voto) async {
    if (state.isLoading) return false;
    final claves = ref.read(idempotenciaProvider.notifier);
    final formulario = 'cu63-voto-$acuerdoId-${voto.value}';
    state = const AsyncLoading<void>();
    try {
      await DefaultApi(ref.read(dioProvider)).votarAcuerdo(
        acuerdoId: acuerdoId,
        idempotencyKey: claves.claveDe(formulario),
        entradaVoto: EntradaVoto(voto: voto),
      );
      claves.cerrar(formulario);
      state = const AsyncData(null);
      return true;
    } catch (e) {
      final error = errorDeDominio(e);
      if (error is ErrorDeApi && error.estado == 422) claves.cerrar(formulario);
      state = AsyncError(error, StackTrace.current);
      return false;
    }
  }
}

final votarProvider = AsyncNotifierProvider.autoDispose<Votar, void>(Votar.new);
