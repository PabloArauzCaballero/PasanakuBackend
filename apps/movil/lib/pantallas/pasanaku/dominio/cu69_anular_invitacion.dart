import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import 'memoria_de_la_sesion.dart';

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
    hechas.olvidar((grupoId: grupoId, telefono: telefono));
  } catch (e) {
    throw errorDeDominio(e);
  }
}
