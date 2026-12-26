import 'dart:math';

import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import 'memoria_de_la_sesion.dart';

/// CU-69 · invitar a un contacto. El mensaje que se envía lo redacta el backend con
/// una plantilla aprobada (CU-80): esta pantalla nunca compone el texto de la
/// invitación ni revela datos de otros integrantes (regla del CU, flujo 3).
class InvitarAlGrupo extends AsyncNotifier<SalidaInvitacion?> {
  /// Cada pedido (a quién, por dónde, con qué nombre) tiene su clave (311): cambiar algo es otra
  /// invitación; volver al mismo pedido usa la que ya tenía.
  String _formularioDe(PedidoDeInvitacion pedido) {
    final conocido = ref.read(pedidosDeInvitacionProvider)[pedido];
    if (conocido != null) return conocido;
    final azar = Random.secure();
    final nuevo =
        'cu69-invitar-${azar.nextInt(1 << 31)}-${azar.nextInt(1 << 31)}';
    ref.read(pedidosDeInvitacionProvider.notifier).recordar(pedido, nuevo);
    return nuevo;
  }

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
    final PedidoDeInvitacion pedido = (
      grupoId: grupoId,
      telefono: telefonoInvitado,
      canal: canal.name,
      nombre: nombreSugerido,
    );
    final formulario = _formularioDe(pedido);
    final clave = claves.claveDe(formulario);
    // La respuesta puede llegar con otra persona en el teléfono: esa no se guarda ni se muestra.
    final sesion = ref.read(sesionProvider);
    final generacion = sesion.generacion;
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
      if (sesion.generacion != generacion) return;
      ref.read(pedidosDeInvitacionProvider.notifier).olvidar(pedido);
      final id = r.data?.invitacionId;
      if (id != null) {
        ref.read(invitacionesHechasProvider.notifier).recordar((
          grupoId: grupoId,
          telefono: telefonoInvitado,
        ), id);
      }
      state = AsyncData(r.data);
    } catch (e) {
      claves.trasElFallo(formulario, e);
      if (sesion.generacion != generacion) return;
      state = AsyncError(errorDeDominio(e), StackTrace.current);
    }
  }
}

final invitarAlGrupoProvider =
    AsyncNotifierProvider<InvitarAlGrupo, SalidaInvitacion?>(
      InvitarAlGrupo.new,
    );
