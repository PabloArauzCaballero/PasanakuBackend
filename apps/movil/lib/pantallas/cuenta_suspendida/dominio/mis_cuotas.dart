import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/errores.dart';
import '../../pasanaku/aporte/dominio/obligacion_abierta.dart';
import '../../pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import '../../pasanaku/dominio/mis_grupos.dart';

/// Las cuotas que la persona puede pagar con la cuenta suspendida, la que vence primero adelante.
/// `null`: el servidor hoy no lo abre. Lo decide él y la app solo pregunta.
final misCuotasProvider = FutureProvider.autoDispose<List<ObligacionAbierta>?>((
  ref,
) async {
  try {
    final grupos = await ref.watch(misGruposProvider.future);
    final listas = await Future.wait([
      for (final g in grupos)
        // Un grupo sin cuotas mías todavía responde 404: no es una caída.
        ref
            .watch(obligacionesAbiertasProvider(g.participanteId).future)
            .onError<CuotaNoEncontrada>((_, _) => const []),
    ]);
    return [for (final l in listas) ...l]
      ..sort((a, b) => a.vence.compareTo(b.vence));
  } catch (e) {
    if (e case ErrorDeApi(estado: 403)) return null;
    rethrow;
  }
});
