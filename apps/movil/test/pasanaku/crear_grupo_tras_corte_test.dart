import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_crear_grupo.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_crear_grupo.dart';

/// Lo que se lee cuando el servidor rechaza el alta y no hay un campo para marcar. Backend simulado: cada respuesta de
/// `POST /grupos` sale en orden (`grupos.yaml`).
Future<List<String?>> _montar(
  WidgetTester tester,
  List<Map<String, dynamic>?> respuestas,
) async {
  tester.view.physicalSize = const Size(1080, 7000);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final (:dio, adaptador: _) = dioSimulado();
  final claves = <String?>[];
  dio.interceptors.add(
    InterceptorsWrapper(
      onRequest: (o, h) {
        if (o.method != 'POST' || o.path != '/grupos') return h.next(o);
        claves.add(o.headers['Idempotency-Key'] as String?);
        final cuerpo = respuestas.removeAt(0);
        h.reject(
          cuerpo == null
              ? DioException.connectionError(requestOptions: o, reason: 'corte')
              : DioException.badResponse(
                  statusCode: 422,
                  requestOptions: o,
                  response: Response<dynamic>(
                    requestOptions: o,
                    statusCode: 422,
                    data: cuerpo,
                  ),
                ),
          // Que pase por los interceptores de la app, como un error de verdad.
          true,
        );
      },
    ),
  );
  await tester.pumpWidget(conApp(const PantallaCrearGrupo(), dio: dio));
  await asentar(tester);
  await _escribir(tester, 0, 'Grupo de prueba');
  await _escribir(tester, 1, '200,00');
  await siguientePaso(tester, veces: 2);
  await _crear(tester);
  return claves;
}

Future<void> _escribir(WidgetTester tester, int campo, String texto) async {
  await tester.enterText(find.byType(EditableText).at(campo), texto);
  await tester.pump();
}

Future<void> _crear(WidgetTester tester) async {
  await tester.tap(find.widgetWithText(Boton, 'Crear grupo'));
  await asentar(tester);
}

void main() {
  testWidgets(
    'corte de red y un dato cambiado: no crea otro y dice que el grupo puede estar creado',
    (tester) async {
      final claves = await _montar(tester, [
        null,
        {'codigo': 'AP-CU20-02', 'mensaje': 'x', 'trazaId': 'traza-02'},
      ]);
      await pasoAnterior(tester);
      await pasoAnterior(tester);
      await _escribir(tester, 0, 'Otro nombre');
      await siguientePaso(tester, veces: 2);
      await _crear(tester);

      expect(claves, hasLength(2));
      expect(claves.first, isNotNull);
      expect(claves.last, claves.first, reason: 'la misma clave');
      expect(
        find.text(
          'Puede que el grupo ya se haya creado. Miralo en Grupos antes de crear otro.',
        ),
        findsOneWidget,
      );
      expect(find.textContaining('habilitada'), findsNothing);
      expect(find.textContaining('traza-02'), findsOneWidget);
    },
  );

  testWidgets(
    'un rechazo que no llega a marcar ningún campo se explica igual',
    (tester) async {
      await _montar(tester, [
        {
          'codigo': 'AP-CU20-07',
          'mensaje': 'x',
          'detalle': {'cuposMax': 200, 'aporteMax': '9000.00', 'moneda': 'BOB'},
          'trazaId': 'traza-07',
        },
      ]);
      expect(find.textContaining('Revisá lo marcado'), findsNothing);
      expect(
        find.textContaining('Tu etapa todavía no permite un grupo de este'),
        findsOneWidget,
      );
    },
  );
}
