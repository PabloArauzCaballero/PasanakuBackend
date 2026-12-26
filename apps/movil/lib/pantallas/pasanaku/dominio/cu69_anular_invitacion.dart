import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';

typedef Invitado = ({String grupoId, String telefono});

/// Las invitaciones por número hechas en esta sesión, para poder anularlas: el servidor entrega
/// el identificador solo al crearlas y no tiene una ruta que las liste. Vive en memoria y se
/// vacía al cambiar la sesión; los teléfonos no se guardan en el dispositivo.
class InvitacionesHechas extends Notifier<Map<Invitado, String>> {
  @override
  Map<Invitado, String> build() {
    ref.watch(generacionDeSesionProvider);
    return {};
  }

  void recordar(String grupoId, String telefono, String invitacionId) =>
      state = {...state, (grupoId: grupoId, telefono: telefono): invitacionId};

  void olvidar(String grupoId, String telefono) =>
      state = {...state}..remove((grupoId: grupoId, telefono: telefono));
}

final invitacionesHechasProvider =
    NotifierProvider<InvitacionesHechas, Map<Invitado, String>>(
      InvitacionesHechas.new,
    );

/// CU-69 · anular la invitación hecha a un número. Repetirla es seguro. Quién puede lo decide el
/// servidor: la app solo ofrece el botón a quien ya logró invitar.
Future<void> anularInvitacion(
  WidgetRef ref, {
  required String grupoId,
  required String telefono,
  required String invitacionId,
}) async {
  final hechas = ref.read(invitacionesHechasProvider.notifier);
  try {
    await DefaultApi(
      ref.read(dioProvider),
    ).revocarInvitacionDelGrupo(grupoId: grupoId, invitacionId: invitacionId);
    hechas.olvidar(grupoId, telefono);
  } catch (e) {
    throw errorDeDominio(e);
  }
}
