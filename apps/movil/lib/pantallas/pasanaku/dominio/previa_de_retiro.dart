import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';

export 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart'
    show PreviaDeRetiro, PreviaDeRetiroMomentoEnum, PreviaDeRetiroPosicionEnum;

/// CU-65 · cómo quedaría si se retira ahora: la misma cuenta que hace el servidor al pedirlo. Si no
/// puede irse, falla con el mismo rechazo (`AP-CU65-06`, `AP-CU65-02`…).
final previaDeRetiroProvider = FutureProvider.autoDispose
    .family<PreviaDeRetiro, String>((ref, grupoId) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await DefaultApi(
          ref.watch(dioProvider),
        ).consultarPreviaDeRetiro(grupoId: grupoId);
        return r.data!;
      } catch (e) {
        throw errorDeDominio(e);
      }
    });
