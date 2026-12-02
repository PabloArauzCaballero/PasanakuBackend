import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart' as grupos;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/cliente.dart';
import '../../../../proveedores/sesion.dart';
import 'obligacion_abierta.dart';
import 'proveedores_de_obligaciones.dart';

/// UX-M-01: la cuota que vence primero entre todas mis participaciones, para que «Aportar»
/// de la billetera vaya directo a pagarla. Nula si no hay ninguna o si no se pudo leer: en
/// ese caso la billetera abre la lista de grupos, como antes.
final proximaCuotaProvider = FutureProvider.autoDispose<ObligacionAbierta?>((
  ref,
) async {
  ref.watch(generacionDeSesionProvider);
  final dio = ref.watch(dioProvider);
  final puerto = ref.watch(puertoDeObligacionesProvider);
  final r = await grupos.DefaultApi(dio).listarMisParticipaciones();
  final todas = <ObligacionAbierta>[];
  for (final p in r.data ?? const <grupos.Participacion>[]) {
    try {
      todas.addAll(await puerto.abiertas(p.participanteId));
    } on LecturaDeCuotaNoDisponible {
      return null;
    }
  }
  final abiertas = todas.where((o) => !o.pagada).toList()
    ..sort((a, b) => (a.vence ?? '9999').compareTo(b.vence ?? '9999'));
  return abiertas.firstOrNull;
});
