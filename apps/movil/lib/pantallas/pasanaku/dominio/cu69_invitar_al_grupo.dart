import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import 'cu69_anular_invitacion.dart';

/// CU-69 · invitar a un contacto. El mensaje que se envía lo redacta el backend con
/// una plantilla aprobada (CU-80): esta pantalla nunca compone el texto de la
/// invitación ni revela datos de otros integrantes (regla del CU, flujo 3).
class InvitarAlGrupo extends AsyncNotifier<SalidaInvitacion?> {
  /// Un pedido por número: cambiarlo es otra invitación y lleva otra clave (311). Repetir el
  /// mismo, aunque en el medio se haya invitado a otra persona, usa la que ya tenía.
  static String formularioId(String grupoId, String telefono) =>
      'cu69-invitar-$grupoId-$telefono';

  @override
  Future<SalidaInvitacion?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> enviar({
    required String grupoId,
    required String telefonoInvitado,
    required EntradaInvitacionCanalEnum canal,
    String? nombreSugerido,
  }) async {
    if (state.isLoading) return;
    state = const AsyncLoading<SalidaInvitacion?>();
    final dio = ref.read(dioProvider);
    final claves = ref.read(idempotenciaProvider.notifier);
    final formulario = formularioId(grupoId, telefonoInvitado);
    final clave = claves.claveDe(
      formulario,
      contenido: '${canal.name}|${nombreSugerido ?? ''}',
    );
    try {
      final r = await DefaultApi(dio).invitarAlGrupo(
        grupoId: grupoId,
        idempotencyKey: clave,
        entradaInvitacion: EntradaInvitacion(
          telefonoInvitado: telefonoInvitado,
          canal: canal,
          nombreSugerido: nombreSugerido,
        ),
      );
      claves.cerrar(formulario);
      final id = r.data?.invitacionId;
      if (id != null) {
        ref
            .read(invitacionesHechasProvider.notifier)
            .recordar(grupoId, telefonoInvitado, id);
      }
      state = AsyncData(r.data);
    } catch (e) {
      claves.trasElFallo(formulario, e);
      state = AsyncError(errorDeDominio(e), StackTrace.current);
    }
  }
}

final invitarAlGrupoProvider =
    AsyncNotifierProvider<InvitarAlGrupo, SalidaInvitacion?>(
      InvitarAlGrupo.new,
    );
