import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/cliente.dart';
import '../../../../proveedores/sesion.dart';
import 'mi_expediente.dart';

const _ruta = '/incumplimientos/mios';

/// Los casos de quien tiene la sesión, del más nuevo al más viejo. El servidor devuelve solo los
/// propios: la app no manda ningún identificador de persona.
final misExpedientesProvider = FutureProvider.autoDispose<List<MiExpediente>>((
  ref,
) async {
  ref.watch(generacionDeSesionProvider);
  try {
    final r = await ref
        .watch(dioProvider)
        .get<Map<String, dynamic>>(_ruta, queryParameters: {'limite': 50});
    return [
      for (final e in r.data!['items'] as List<dynamic>)
        MiExpediente.desde(e as Map<String, dynamic>),
    ];
  } catch (e) {
    throw errorDeDominio(e);
  }
});

final miExpedienteProvider = FutureProvider.autoDispose
    .family<MiExpediente, String>((ref, id) async {
      ref.watch(generacionDeSesionProvider);
      try {
        final r = await ref
            .watch(dioProvider)
            .get<Map<String, dynamic>>('$_ruta/${Uri.encodeComponent(id)}');
        return MiExpediente.desde(r.data!);
      } catch (e) {
        throw errorDeDominio(e);
      }
    });
