import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import '../../pasanaku/expediente/dominio/responder_el_caso.dart';
import 'mi_medida.dart';

/// Lo mínimo que acepta el servidor.
const minimoDelEscrito = 20;

/// Manda la respuesta o la apelación de la medida. La misma clave mientras no cambie el texto: un corte y
/// un reintento no presentan dos.
class ResponderLaMedida extends AsyncNotifier<bool> {
  ResponderLaMedida(this.pedido);
  final EscritoPedido pedido;

  @override
  Future<bool> build() async {
    ref.watch(generacionDeSesionProvider);
    return false;
  }

  Future<void> enviar() async {
    if (state.isLoading) return;
    state = const AsyncLoading<bool>();
    final argumento = ref.read(borradorProvider(pedido)).texto.trim();
    final claves = ref.read(idempotenciaProvider.notifier);
    final intento = 'medida-${pedido.tipo.name}-${pedido.expedienteId}';
    try {
      await ref
          .read(dioProvider)
          .post<Map<String, dynamic>>(
            '/identidad/medidas-cuenta/${Uri.encodeComponent(pedido.expedienteId)}'
            '/${pedido.tipo.name}',
            data: {'argumento': argumento},
            options: Options(
              headers: {
                'Idempotency-Key': claves.claveDe(
                  intento,
                  contenido: argumento,
                ),
              },
            ),
          );
      claves.cerrar(intento);
      if (!ref.mounted) return;
      ref.read(borradorProvider(pedido).notifier).vaciar();
      ref.invalidate(miMedidaProvider);
      state = const AsyncData(true);
    } catch (e) {
      if (!ref.mounted) return;
      final error = errorDeDominio(e);
      claves.trasElFallo(intento, error);
      state = AsyncError(error, StackTrace.current);
      // El servidor contestó que no: la medida puede haber cambiado mientras escribía.
      if (error is ErrorDeApi) ref.invalidate(miMedidaProvider);
    }
  }
}

final responderLaMedidaProvider = AsyncNotifierProvider.autoDispose
    .family<ResponderLaMedida, bool, EscritoPedido>(ResponderLaMedida.new);
