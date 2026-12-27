import 'dart:convert';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_crear_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/tope_del_recargo.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import 'ayudas_crear_grupo.dart';

/// Lo que comparten las pruebas del tope del recargo (R-GRP-24). Backend simulado con `http_mock_adapter`
/// (doble declarado del contrato `grupos.yaml` 3.12.0).
final campoDelTope = find.descendant(
  of: find.byType(CampoTopeDelRecargo),
  matching: find.byType(EditableText),
);

const ayudaDelTope =
    'El recargo por atraso nunca pasa de este monto ni de la cuota. '
    'Si no ponés nada, el máximo es 100.';
const topePasado = 'El máximo es Bs 100,00. Bajá el monto o dejalo vacío.';

/// Monta «Crear grupo» con nombre y aporte escritos; devuelve los cuerpos de los `POST /grupos`.
Future<List<Map<String, dynamic>>> montarConAporte(
  WidgetTester tester, {
  Map<String, dynamic>? rechazo,
  Size tamano = const Size(1080, 7000),
  double letra = 1,
}) async {
  tester.view.physicalSize = tamano;
  tester.view.devicePixelRatio = 1;
  tester.platformDispatcher.textScaleFactorTestValue = letra;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
  final (:dio, :adaptador) = dioSimulado();
  final cuerpos = <Map<String, dynamic>>[];
  dio.interceptors.add(
    InterceptorsWrapper(
      onRequest: (o, h) {
        if (o.method == 'POST' && o.path == '/grupos') {
          final d = o.data;
          cuerpos.add(
            Map<String, dynamic>.from((d is String ? jsonDecode(d) : d) as Map),
          );
        }
        h.next(o);
      },
    ),
  );
  adaptador.onPost(
    '/grupos',
    (s) => rechazo == null
        ? s.reply(201, ejemplo('grupos', 'crearGrupo', 'ok')['cuerpo'])
        : s.reply(422, rechazo),
    data: Matchers.any,
  );
  await tester.pumpWidget(conApp(const PantallaCrearGrupo(), dio: dio));
  await asentar(tester);
  await tester.pump();
  final campos = find.byType(EditableText);
  await tester.enterText(campos.at(0), 'Grupo de prueba');
  await tester.enterText(campos.at(1), '200,00');
  await tester.pump();
  return cuerpos;
}

Future<void> crearGrupo(WidgetTester tester) async {
  await siguientePaso(tester, veces: 2);
  await tester.tap(find.widgetWithText(Boton, 'Crear grupo'));
  await asentar(tester);
}
