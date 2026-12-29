import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cliente.dart';
import '../../dominio/cu13_consultar_saldo.dart';
import '../../dominio/dia_boliviano.dart';
import 'movimientos_del_periodo.dart';

/// Un período elegido; los días son de calendario de Bolivia e incluyen los dos extremos.
typedef PeriodoDeMovimientos = ({
  String cuentaId,
  DateTime desde,
  DateTime hasta,
});

/// Los movimientos para mostrar un período; `corta`: puede faltar alguno.
typedef LecturaDelPeriodo = ({
  List<MovimientoBilletera> movimientos,
  bool corta,
});

/// Tope de páginas que se piden para un período: 1000 movimientos.
const paginasDeUnPeriodo = 10;
const _porPagina = 100;

/// CU-13 · si lo reciente cubre el período se usa eso, sin pedir nada; si no, se pide el período
/// (nucleo-financiero 3.54.0). Un servidor anterior ignora el período y la pantalla lo avisa.
final lecturaDelPeriodoProvider = Provider.autoDispose
    .family<AsyncValue<LecturaDelPeriodo>, PeriodoDeMovimientos>((ref, p) {
      final reciente = ref.watch(movimientosBilleteraProvider(p.cuentaId));
      return reciente.when(
        loading: () => const AsyncLoading(),
        error: AsyncError.new,
        data: (r) =>
            lecturaPudoQuedarCorta(
              r.movimientos,
              limite: _porPagina,
              desde: p.desde,
            )
            ? ref.watch(_delServidorProvider(p))
            : AsyncData((movimientos: r.movimientos, corta: false)),
      );
    });

/// El período pedido al servidor, siguiendo el cursor.
final _delServidorProvider = FutureProvider.autoDispose
    .family<LecturaDelPeriodo, PeriodoDeMovimientos>((ref, p) async {
      // Si cambia lo reciente (un pago, una recarga), el período se relee.
      ref.watch(movimientosBilleteraProvider(p.cuentaId));
      String dia(DateTime d) => d.toIso8601String().substring(0, 10);
      try {
        final dio = ref.read(dioProvider);
        final todos = <MovimientoBilletera>[];
        String? siguiente;
        for (var i = 0; i < paginasDeUnPeriodo; i++) {
          final r = await dio.get<Map<String, dynamic>>(
            '/billetera/${p.cuentaId}/movimientos',
            queryParameters: {
              'limite': _porPagina,
              'desde': dia(p.desde),
              'hasta': dia(p.hasta),
              'antesDe': ?siguiente,
            },
          );
          final pagina = ListaMovimientosBilletera.fromJson(r.data!);
          todos.addAll(pagina.movimientos);
          siguiente = pagina.siguiente;
          if (siguiente == null) break;
        }
        // Un servidor anterior ignora el período: manda algo posterior a él, o una sola
        // página llena sin cursor (si el período llega hasta hoy no hay nada posterior).
        final sinRecortar =
            todos.any(
              (m) => diaEnBolivia(m.registradoEn).isAfter(p.hasta),
            ) ||
            (siguiente == null && todos.length == _porPagina);
        return (
          movimientos: todos,
          corta: sinRecortar
              ? lecturaPudoQuedarCorta(
                  todos,
                  limite: _porPagina,
                  desde: p.desde,
                )
              : siguiente != null,
        );
      } catch (_) {
        // Sin el período se muestra lo reciente, avisando que puede faltar.
        final reciente = await ref.read(
          movimientosBilleteraProvider(p.cuentaId).future,
        );
        return (movimientos: reciente.movimientos, corta: true);
      }
    });
