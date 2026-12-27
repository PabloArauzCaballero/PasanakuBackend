import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart' as grupos;
import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart'
    as nucleo;
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../dominio/cliente.dart';
import '../../../../proveedores/sesion.dart';
import '../../dominio/mis_grupos.dart';
import 'lo_que_me_corresponde.dart';

const _porPagina = 50;

/// Lo que me corresponde de los grupos que terminaron o de los que me fui. Se lee completo: son
/// grupos de una persona, y un pago que quedara en la página siguiente parecería que no existe.
final loQueMeCorrespondeProvider = FutureProvider.autoDispose<List<Corresponde>>((
  ref,
) async {
  ref.watch(generacionDeSesionProvider);
  final dio = ref.watch(dioProvider);
  // El nombre es un adorno: si no se pudo leer, la lista sale igual sin él.
  final nombres = ref
      .watch(misGruposProvider.future)
      .then(
        (l) => {
          for (final g in l)
            if (g.nombre != null) g.grupoId: g.nombre!,
        },
        onError: (_) => const <String, String>{},
      );
  final repartos = _repartos(dio);
  final retiros = _retiros(dio);
  try {
    // Los dos o ninguno: con uno solo faltaría algo y la persona no se enteraría.
    await Future.wait<void>([repartos, retiros]);
  } catch (e) {
    throw errorDeDominio(e);
  }
  return loQueCorresponde(
    repartos: await repartos,
    retiros: await retiros,
    nombres: await nombres,
  );
});

Future<List<nucleo.Reparto>> _repartos(Dio dio) => _todo((despuesDe) async {
  final p = (await nucleo.DefaultApi(
    dio,
  ).listarMisRepartos(limite: _porPagina, despuesDe: despuesDe)).data!;
  return (p.items, p.proximo);
});

Future<List<grupos.MiRetiroDeGrupo>> _retiros(Dio dio) =>
    _todo((despuesDe) async {
      final p = (await grupos.DefaultApi(dio).listarMisRetirosDeGrupos(
        limite: _porPagina,
        despuesDe: despuesDe,
      )).data!;
      return (p.items, p.proximo);
    });

Future<List<T>> _todo<T>(
  Future<(List<T>, String?)> Function(String? despuesDe) pagina,
) async {
  final todo = <T>[];
  String? cursor;
  do {
    final (items, proximo) = await pagina(cursor);
    todo.addAll(items);
    // Un cursor que no avanza no puede dejar la pantalla pidiendo para siempre.
    cursor = proximo == cursor ? null : proximo;
  } while (cursor != null);
  return todo;
}
