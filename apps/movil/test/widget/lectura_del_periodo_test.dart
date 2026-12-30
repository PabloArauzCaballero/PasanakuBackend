import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/billetera/lectura_del_periodo.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// CU-13 · los movimientos de un período (nucleo-financiero 3.54.0). El servidor está
/// doblado (regla 65): responde por los parámetros que recibe.
void main() {
  Map<String, Object> mov(int i, String cuando) => {
    'id': '00000000-0000-4000-8000-${i.toString().padLeft(12, '0')}',
    'sentido': 'CREDITO',
    'monto': {'monto': '1.00', 'moneda': 'BOB'},
    'saldoDisponiblePosterior': {'monto': '1.00', 'moneda': 'BOB'},
    'saldoRetenidoPosterior': {'monto': '0.00', 'moneda': 'BOB'},
    'glosa': 'Movimiento $i',
    'registradoEn': cuando,
  };

  // Lo reciente llena las 100 y no llega hasta septiembre.
  final recientes = [
    for (var i = 0; i < 100; i++) mov(i, '2026-11-20T12:00:00Z'),
  ];

  Future<(LecturaDelPeriodo, List<Map<String, dynamic>>)> leer(
    Map<String, Object> Function(Map<String, dynamic> q) responder, {
    DateTime? hasta,
  }) async {
    final pedidos = <Map<String, dynamic>>[];
    final dio = Dio()
      ..interceptors.add(
        InterceptorsWrapper(
          onRequest: (o, h) {
            pedidos.add(o.queryParameters);
            h.resolve(
              Response(
                requestOptions: o,
                statusCode: 200,
                data: <String, dynamic>{
                  'cuentaId': 'c1',
                  ...responder(o.queryParameters),
                },
              ),
            );
          },
        ),
      );
    final caja = ProviderContainer(
      overrides: [dioProvider.overrideWithValue(dio)],
    );
    addTearDown(caja.dispose);
    final clave = (
      cuentaId: 'c1',
      desde: DateTime(2026, 9, 1),
      hasta: hasta ?? DateTime(2026, 9, 30),
    );
    caja.listen(lecturaDelPeriodoProvider(clave), (_, _) {});
    while (caja.read(lecturaDelPeriodoProvider(clave)).isLoading) {
      await Future<void>.delayed(Duration.zero);
    }
    return (caja.read(lecturaDelPeriodoProvider(clave)).requireValue, pedidos);
  }

  test('pide el período y sigue el cursor hasta la última página', () async {
    const siguiente = '00000000-0000-4000-8000-000000000500';
    final (r, pedidos) = await leer((q) {
      if (q['desde'] == null) return {'movimientos': recientes};
      return q['antesDe'] == null
          ? {
              'movimientos': [mov(500, '2026-09-20T12:00:00Z')],
              'siguiente': siguiente,
            }
          : {
              'movimientos': [mov(501, '2026-09-02T12:00:00Z')],
            };
    });
    expect(r.movimientos, hasLength(2));
    expect(r.corta, isFalse);
    expect(pedidos[1]['desde'], '2026-09-01');
    expect(pedidos[1]['hasta'], '2026-09-30');
    expect(pedidos[2]['antesDe'], siguiente);
  });

  test('si lo reciente ya cubre el período no pide nada más', () async {
    final (r, pedidos) = await leer(
      (q) => {
        'movimientos': [mov(1, '2026-09-10T12:00:00Z')],
      },
    );
    expect(pedidos, hasLength(1));
    expect(r.corta, isFalse);
  });

  test('un servidor anterior ignora el período: se avisa que falta', () async {
    final (r, _) = await leer((q) => {'movimientos': recientes});
    expect(r.corta, isTrue);
  });

  test(
    'un servidor anterior y un período que llega hasta hoy: también se avisa',
    () async {
      final (r, _) = await leer(
        (q) => {'movimientos': recientes},
        hasta: DateTime(2026, 11, 30),
      );
      expect(r.corta, isTrue);
    },
  );

  test('un período con más de lo que se pide queda marcado', () async {
    final (r, pedidos) = await leer(
      (q) => q['desde'] == null
          ? {'movimientos': recientes}
          : {
              'movimientos': [mov(9, '2026-09-10T12:00:00Z')],
              'siguiente': '00000000-0000-4000-8000-000000000009',
            },
    );
    expect(pedidos, hasLength(1 + paginasDeUnPeriodo));
    expect(r.corta, isTrue);
  });

  test(
    'si el pedido del período falla, muestra lo reciente y lo avisa',
    () async {
      final (r, _) = await leer((q) {
        if (q['desde'] == null) return {'movimientos': recientes};
        return {'movimientos': 'no es una lista'};
      });
      expect(r.movimientos, hasLength(100));
      expect(r.corta, isTrue);
    },
  );
}
