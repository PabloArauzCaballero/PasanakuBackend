import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';

/// `GET /usuarios/{usuarioId}/kyc`: el nivel de verificación vigente de **esta** persona
/// (H6.S4.M1). El contrato dice «cada quien lee el suyo»: el servidor vuelve a validar la
/// sesión, esto no autoriza nada. Devuelve `null` si no hay sesión.
final nivelKycDeLaSesionProvider = FutureProvider<NivelKycNivelEnum?>((
  ref,
) async {
  ref.watch(generacionDeSesionProvider);
  final usuarioId = await ref.read(sesionProvider).usuarioId();
  if (usuarioId == null) return null;
  final r = await DefaultApi(
    ref.read(dioProvider),
  ).consultarNivelKyc(usuarioId: usuarioId);
  return r.data?.nivel;
});
