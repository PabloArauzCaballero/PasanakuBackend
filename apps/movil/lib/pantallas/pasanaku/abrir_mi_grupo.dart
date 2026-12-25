import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../proveedores/sesion.dart';
import 'dominio/mis_grupos.dart';

/// La etiqueta del hero compartido entre la tarjeta del grupo y el título de su detalle
/// (H5.S2.M3). Una por grupo: el identificador del servidor, nunca el nombre.
String etiquetaDeHeroeDelGrupo(String grupoId) => 'grupo-$grupoId';

/// Abre el grupo entero —integrantes, firma y orden de cobro— y desde ahí mis aportes
/// (2026-10-20). Lo usan la pestaña Grupos y el resumen del inicio (2026-10-21):
/// el mismo destino, se entre por donde se entre.
Future<void> abrirMiGrupo(
  BuildContext context,
  WidgetRef ref,
  GrupoMio grupo, {
  required String nombre,
}) async {
  final usuarioId = await ref.read(sesionProvider).usuarioId() ?? '';
  if (!context.mounted) return;
  await context.push(
    Uri(
      path: '/pasanaku/grupos/${grupo.grupoId}',
      queryParameters: {
        'participante': grupo.participanteId,
        'usuario': usuarioId,
        'nombre': nombre,
      },
    ).toString(),
  );
}
