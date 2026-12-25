import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/en_paralelo.dart';
import '../../../../proveedores/sesion.dart';
import '../../dominio/mis_grupos.dart';
import 'obligacion_abierta.dart';
import 'proveedores_de_obligaciones.dart';

/// H6.S1.M1 / H6.S2.M1: TODAS mis cuotas abiertas, la que vence primero adelante. Vacía = ninguna
/// participación debe nada. Si alguna lectura falló y no apareció ninguna cuota, LANZA: la billetera tiene
/// que avisar que no pudo leer, no fingir que no hay nada (R3-15).
///
/// Un 404 de una participación propia es «sin obligaciones de las que grupos pueda dar fe»
/// (contrato, REV1-R3-02): no hay nada que pagar ahí, no es una falla.
///
/// Los grupos salen de [misGruposProvider]: `/grupos/participaciones` se pide UNA vez y la
/// comparten las tarjetas de Inicio y esta lectura. Se mira solo QUÉ participaciones hay, así que
/// refrescar los grupos sin cambios no vuelve a pedir las cuotas. Las cuotas se leen de a
/// [lecturasALaVez] grupos: de a uno, seis grupos eran seis viajes en fila.
final misCuotasAbiertasProvider =
    FutureProvider.autoDispose<List<ObligacionAbierta>>((ref) async {
      ref.watch(generacionDeSesionProvider);
      final puerto = ref.watch(puertoDeObligacionesProvider);
      final participantes = await ref.watch(
        misGruposProvider.selectAsync(
          (l) => l.map((g) => g.participanteId).join(','),
        ),
      );
      if (participantes.isEmpty) return const [];
      final todas = <ObligacionAbierta>[];
      Object? falla;
      await enParalelo(participantes.split(','), lecturasALaVez, (id) async {
        try {
          todas.addAll(await puerto.abiertas(id));
        } on CuotaNoEncontrada {
          return;
        } catch (e) {
          falla ??= e;
        }
      });
      // Llegan en cualquier orden: con el mismo vencimiento desempata el id, para que la
      // «próxima» sea siempre la misma.
      final abiertas = todas.where((o) => o.admitePago).toList()
        ..sort((a, b) {
          final porFecha = a.vence.compareTo(b.vence);
          return porFecha != 0
              ? porFecha
              : a.obligacionId.compareTo(b.obligacionId);
        });
      if (abiertas.isEmpty && falla != null) throw falla!;
      return abiertas;
    });

/// Cuántas lecturas de cuotas van a la vez. Con más, un navegador (seis conexiones por
/// servidor en HTTP/1.1) dejaría esperando al saldo.
const lecturasALaVez = 4;

/// UX-M-01: la que vence primero de [misCuotasAbiertasProvider].
final proximaCuotaProvider = FutureProvider.autoDispose<ObligacionAbierta?>(
  (ref) async =>
      (await ref.watch(misCuotasAbiertasProvider.future)).firstOrNull,
);
