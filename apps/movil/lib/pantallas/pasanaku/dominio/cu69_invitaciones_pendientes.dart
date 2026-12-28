import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';

/// CU-69 · las invitaciones a un número que quien pregunta todavía puede anular, también las hechas
/// desde otro teléfono o antes de cerrar la app (312). `null`: no administra el grupo, así que no
/// hay nada que ofrecerle.
final invitacionesPendientesProvider = FutureProvider.autoDispose
    .family<List<InvitacionPendiente>?, String>((ref, grupoId) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await DefaultApi(
          ref.read(dioProvider),
        ).listarInvitacionesDelGrupo(grupoId: grupoId);
        return r.data!.invitaciones;
      } catch (e) {
        final error = errorDeDominio(e);
        if (error is ErrorDeApi && error.codigo == 'AP-CU69-07') return null;
        throw error;
      }
    });
