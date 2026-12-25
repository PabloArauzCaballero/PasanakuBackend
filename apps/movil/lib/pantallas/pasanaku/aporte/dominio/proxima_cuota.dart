import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart' as grupos;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/cliente.dart';
import '../../../../proveedores/sesion.dart';
import 'obligacion_abierta.dart';
import 'proveedores_de_obligaciones.dart';

/// H6.S1.M1 / H6.S2.M1: TODAS mis cuotas abiertas, la que vence primero adelante. Vacía = ninguna
/// participación debe nada. Si alguna lectura falló y no apareció ninguna cuota, LANZA: la billetera tiene
/// que avisar que no pudo leer, no fingir que no hay nada (R3-15).
///
/// Un 404 de una participación propia es «sin obligaciones de las que grupos pueda dar fe»
/// (contrato, REV1-R3-02): no hay nada que pagar ahí, no es una falla.
final misCuotasAbiertasProvider =
    FutureProvider.autoDispose<List<ObligacionAbierta>>((ref) async {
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
      if (abiertas.isEmpty && falla != null) throw falla;
      return abiertas;
    });

/// UX-M-01: la que vence primero de [misCuotasAbiertasProvider].
final proximaCuotaProvider = FutureProvider.autoDispose<ObligacionAbierta?>(
  (ref) async =>
      (await ref.watch(misCuotasAbiertasProvider.future)).firstOrNull,
);
