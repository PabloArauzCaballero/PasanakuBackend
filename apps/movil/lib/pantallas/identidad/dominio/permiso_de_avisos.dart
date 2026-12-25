import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';

/// Qué pasó al tocar el interruptor.
enum ResultadoDelPermiso { guardado, textoNuevo, sinGuardar }

/// CU-181 · el permiso propio de avisos comerciales (`/identidad/permiso-de-avisos`).
///
/// **El estado es el del servidor, nunca el del dedo**: el interruptor cambia recién cuando
/// la constancia quedó guardada. Si falla, sigue como estaba y se dice.
class PermisoDeAvisosPropio extends AsyncNotifier<PermisoDeAvisos> {
  static const _formulario = 'permiso-de-avisos';

  DefaultApi get _api => DefaultApi(ref.read(dioProvider));

  @override
  Future<PermisoDeAvisos> build() async {
    ref.watch(generacionDeSesionProvider);
    return (await _api.verPermisoDeAvisos()).data!;
  }

  /// Permitir manda la versión del texto que se está mostrando; retirar no pide nada.
  Future<ResultadoDelPermiso> cambiar({required bool permitir}) async {
    final leido = state.value;
    if (leido == null) return ResultadoDelPermiso.sinGuardar;
    final claves = ref.read(idempotenciaProvider.notifier);
    try {
      final r = permitir
          ? await _api.permitirAvisos(
              idempotencyKey: claves.claveDe(
                _formulario,
                contenido: leido.versionTexto,
              ),
              entradaPermisoDeAvisos: EntradaPermisoDeAvisos(
                versionTexto: leido.versionTexto,
              ),
            )
          : await _api.retirarPermisoDeAvisos();
      claves.cerrar(_formulario);
      state = AsyncData(r.data!);
      return ResultadoDelPermiso.guardado;
    } catch (e) {
      claves.trasElFallo(_formulario, e);
      final error = errorDeDominio(e);
      if (error is ErrorDeApi && error.codigo == 'AP-CU181-02') {
        ref.invalidateSelf();
        return ResultadoDelPermiso.textoNuevo;
      }
      return ResultadoDelPermiso.sinGuardar;
    }
  }
}

final permisoDeAvisosProvider =
    AsyncNotifierProvider<PermisoDeAvisosPropio, PermisoDeAvisos>(
      PermisoDeAvisosPropio.new,
    );
