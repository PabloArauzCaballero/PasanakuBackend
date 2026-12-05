import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import 'errores_de_la_tienda.dart';

/// CU-142 · sugerirle algo al socio (`POST /publicidad/socios/{id}/sugerencias`). El servidor
/// elige la compra entregada que la habilita (la app no manda ninguna). Misma política de
/// idempotencia y doble envío que [CalificarCompra].
class SugerirAlSocio extends AsyncNotifier<SalidaSugerencia?> {
  SugerirAlSocio(this.socioId);
  final String socioId;

  String get _formulario => 'cu142-sugerir-$socioId';

  @override
  Future<SalidaSugerencia?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> enviar({
    required EntradaSugerenciaTipoEnum tipo,
    required int estrellas,
    required String texto,
  }) async {
    if (state.isLoading) return;
    state = const AsyncLoading<SalidaSugerencia?>();
    final claves = ref.read(idempotenciaProvider.notifier);
    final limpio = texto.trim();
    try {
      final r = await DefaultApi(ref.read(dioProvider)).sugerirAlSocio(
        socioId: socioId,
        idempotencyKey: claves.claveDe(
          _formulario,
          contenido: '${tipo.value}|$estrellas|$limpio',
        ),
        entradaSugerencia: EntradaSugerencia(
          tipo: tipo,
          estrellas: estrellas,
          texto: limpio,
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

final sugerirAlSocioProvider = AsyncNotifierProvider.autoDispose
    .family<SugerirAlSocio, SalidaSugerencia?, String>(SugerirAlSocio.new);
