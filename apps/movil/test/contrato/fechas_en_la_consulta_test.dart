import 'dart:io';

import 'package:aportaya_cliente_cumplimiento/aportaya_cliente_cumplimiento.dart'
    as cumplimiento;
import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart'
    as nucleo;
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

/// Lo que sale de verdad por la red cuando el cliente generado manda una fecha en la
/// consulta. El servidor rechaza con 400 `AP-VAL-02` el `toString()` de Dart
/// (`2026-12-25 04:00:00.123456Z`): se compara el texto crudo y no `DateTime.parse`, que
/// acepta los dos. El formato lo pone la plantilla del generador, según el contrato.
void main() {
  late HttpServer servidor;
  late Dio dio;
  String? consulta;

  setUp(() async {
    servidor = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    servidor.listen((p) {
      consulta = p.requestedUri.query;
      p.response
        ..statusCode = 503
        ..close();
    });
    dio = Dio(
      BaseOptions(
        baseUrl: 'http://127.0.0.1:${servidor.port}',
        validateStatus: (_) => true,
      ),
    );
  });
  tearDown(() => servidor.close(force: true));

  Future<String> mandar(Future<Object?> Function() pedido) async {
    try {
      await pedido();
    } on DioException {
      // El 503 vacío no es el modelo: acá solo importa lo que se pidió.
    }
    return consulta!;
  }

  Future<String> reclamosDesde(DateTime cursor) => mandar(
    () => cumplimiento.DefaultApi(
      dio,
    ).listarBandejaDeReclamos(despuesDeLimite: cursor, despuesDeId: 'x'),
  );

  test(
    'correcto: un momento sale en ISO-8601, en UTC y con microsegundos',
    () async {
      final q = await reclamosDesde(
        DateTime.utc(2026, 12, 25, 4, 0, 0, 123, 456),
      );
      expect(
        Uri.decodeQueryComponent(q),
        contains('despuesDeLimite=2026-12-25T04:00:00.123456Z&'),
      );
      expect(q, isNot(anyOf(contains('%20'), contains('+'))));
    },
  );

  test(
    'límite: un momento en hora local sale como el mismo instante en UTC',
    () async {
      final local = DateTime(2026, 12, 25, 0, 30);
      final q = Uri.splitQueryString(await reclamosDesde(local));
      expect(q['despuesDeLimite'], local.toUtc().toIso8601String());
      expect(q['despuesDeLimite'], endsWith('Z'));
    },
  );

  test(
    'límite: un cursor con zona del servidor vuelve como el mismo instante',
    () async {
      final q = Uri.splitQueryString(
        await reclamosDesde(DateTime.parse('2026-12-25T00:00:00.123456-04:00')),
      );
      expect(q['despuesDeLimite'], '2026-12-25T04:00:00.123456Z');
    },
  );

  test(
    'correcto: un día sale como día, el que se eligió, sin correrse por la zona',
    () async {
      for (final (desde, hasta) in [
        (DateTime(2026, 12), DateTime(2026, 12, 24, 23, 59)),
        (DateTime.utc(2026, 12), DateTime.utc(2026, 12, 24, 23, 59)),
      ]) {
        final q = await mandar(
          () => nucleo.DefaultApi(
            dio,
          ).emitirExtracto(cuentaId: 'c', desde: desde, hasta: hasta),
        );
        expect(q, 'desde=2026-12-01&hasta=2026-12-24');
      }
    },
  );

  test('límite: sin fecha, no viaja el parámetro', () async {
    final q = await mandar(
      () => cumplimiento.DefaultApi(dio).listarBandejaDeReclamos(),
    );
    expect(q, isNot(contains('despuesDeLimite')));
  });
}
