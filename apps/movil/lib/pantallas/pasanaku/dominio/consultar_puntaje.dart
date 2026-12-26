import 'package:aportaya_cliente_transparencia/aportaya_cliente_transparencia.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/sesion.dart';

/// El puntaje de reputación propio (D-20 "Tu nivel"). `tieneHistorial: false` es
/// `SIN_HISTORIAL` — no es un castigo, es la verdad (CU-71): la pantalla lo trata
/// como un estado normal, no como un error ni como un vacío que invite a reintentar.
final puntajeProvider = FutureProvider.autoDispose
    .family<PuntajeDelUsuario, String>((ref, usuarioId) async {
      ref.watch(generacionDeSesionProvider);
      final dio = ref.watch(dioProvider);
      try {
        // Un aviso lleva a la pantalla sin identificadores: el puntaje es siempre el propio.
        final propio = usuarioId.isEmpty
            ? await ref.read(sesionProvider).usuarioId()
            : usuarioId;
        final r = await DefaultApi(
          dio,
        ).consultarPuntaje(usuarioId: propio ?? usuarioId);
        return r.data!;
      } catch (e) {
        throw errorDeDominio(e);
      }
    });
