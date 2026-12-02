import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart' as grupos;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/cliente.dart';
import '../../../../proveedores/sesion.dart';
import 'obligacion_abierta.dart';
import 'proveedores_de_obligaciones.dart';

/// UX-M-01: la cuota que vence primero entre todas mis participaciones, para que «Aportar»
/// de la billetera vaya directo a pagarla. `null` = ninguna participación tiene cuotas
/// abiertas. Si alguna lectura falló y no apareció ninguna cuota, LANZA: la billetera tiene
/// que avisar que no pudo leer, no fingir que no hay nada (R3-15).
///
/// Un 404 de una participación propia es «sin obligaciones de las que grupos pueda dar fe»
/// (contrato, REV1-R3-02): no hay nada que pagar ahí, no es una falla.
final proximaCuotaProvider = FutureProvider.autoDispose<ObligacionAbierta?>((
  ref,
) async {
  ref.watch(generacionDeSesionProvider);
  final dio = ref.watch(dioProvider);
  final puerto = ref.watch(puertoDeObligacionesProvider);
  final List<grupos.Participacion> participaciones;
  try {
    final r = await grupos.DefaultApi(dio).listarMisParticipaciones();
    participaciones = r.data ?? const <grupos.Participacion>[];
  } catch (e) {
    throw errorDeDominio(e);
  }
  final todas = <ObligacionAbierta>[];
  Object? falla;
  for (final p in participaciones) {
    try {
      todas.addAll(await puerto.abiertas(p.participanteId));
    } on CuotaNoEncontrada {
      continue;
    } catch (e) {
      falla ??= e;
    }
  }
  final abiertas = todas.where((o) => o.admitePago).toList()
    ..sort((a, b) => a.vence.compareTo(b.vence));
  final primera = abiertas.firstOrNull;
  if (primera == null && falla != null) throw falla;
  return primera;
});
