import 'package:aportaya_movil/pantallas/pasanaku/pantalla_solicitudes_del_grupo.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// La recomendación cuya respuesta no llega: se reintenta con el mismo botón o con el otro.
void main() {
  testWidgets('la clave va con lo recomendado y la lista se vuelve a leer', (
    tester,
  ) async {
    final claves = <String>[];
    var lecturas = 0;
    final dio = dioSimulado().dio;
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (pedido, sigue) {
          if (pedido.method == 'GET') {
            lecturas++;
            sigue.resolve(
              Response(
                requestOptions: pedido,
                statusCode: 200,
                data: [
                  {
                    'solicitudId': 's-1',
                    'usuarioId': 'u',
                    'cuposSolicitados': 1,
                    'estado': 'PENDIENTE',
                    'fechaSolicitud': '2026-10-03T12:00:00Z',
                    'nombreVisible': 'Ana',
                    'loResuelveElEquipo': true,
                  },
                ],
              ),
            );
            return;
          }
          claves.add('${pedido.headers['Idempotency-Key']}');
          sigue.reject(
            DioException(
              requestOptions: pedido,
              type: DioExceptionType.receiveTimeout,
            ),
          );
        },
      ),
    );
    await tester.pumpWidget(
      conApp(const PantallaSolicitudesDelGrupo(grupoId: 'g1'), dio: dio),
    );
    await asentar(tester);
    for (final boton in ['Recomendar', 'Recomendar', 'No recomendar']) {
      await tester.tap(find.text(boton));
      await asentar(tester);
    }
    expect(claves, hasLength(3));
    expect(claves[1], claves[0]);
    expect(claves[2], isNot(claves[0]));
    expect(lecturas, 4);
  });
}
