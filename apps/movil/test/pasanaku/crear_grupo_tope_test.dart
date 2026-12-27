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

/// H1.S2.M4 · R-GRP-24: el tope del recargo por atraso es opcional, va en la moneda del grupo y no pasa de
/// 100. Backend simulado con `http_mock_adapter` (doble declarado del contrato `grupos.yaml` 3.12.0).
void main() {
  late List<Map<String, dynamic>> cuerpos;
  final tope = find.descendant(
    of: find.byType(CampoTopeDelRecargo),
    matching: find.byType(EditableText),
  );
  const ayuda =
      'El recargo por atraso nunca pasa de este monto ni de la cuota. '
      'Si no ponés nada, el máximo es 100.';
  const pasado = 'El máximo es Bs 100,00. Bajá el monto o dejalo vacío.';

  Future<void> montar(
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
    cuerpos = [];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.method == 'POST' && o.path == '/grupos') {
            final d = o.data;
            cuerpos.add(
              Map<String, dynamic>.from(
                (d is String ? jsonDecode(d) : d) as Map,
              ),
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
  }

  Future<void> crear(WidgetTester tester) async {
    await siguientePaso(tester, veces: 2);
    await tester.tap(find.widgetWithText(Boton, 'Crear grupo'));
    await asentar(tester);
  }

  Boton continuar(WidgetTester tester) =>
      tester.widget<Boton>(find.widgetWithText(Boton, 'Continuar'));

  testWidgets('vacío: dice cuál es el máximo, deja crear y no manda tope', (
    tester,
  ) async {
    await montar(tester);
    expect(find.text('Tope del recargo por atraso (opcional)'), findsOneWidget);
    expect(find.text(ayuda), findsOneWidget);
    await siguientePaso(tester, veces: 2);
    expect(
      find.textContaining('Recargo por atraso: como máximo Bs 100,00'),
      findsOneWidget,
    );
    await tester.tap(find.widgetWithText(Boton, 'Crear grupo'));
    await asentar(tester);
    expect(cuerpos, hasLength(1));
    expect(cuerpos.single['topeRecargoMora'], isNull);
  });

  testWidgets('correcto: viaja en la moneda del grupo, como texto', (
    tester,
  ) async {
    await montar(tester);
    await tester.enterText(tope, '35,5');
    await tester.pump();
    await siguientePaso(tester, veces: 2);
    expect(
      find.textContaining(
        'Recargo por atraso: como máximo Bs 35,50, y nunca más que la cuota.',
      ),
      findsOneWidget,
    );
    await tester.tap(find.widgetWithText(Boton, 'Crear grupo'));
    await asentar(tester);
    expect(cuerpos.single['topeRecargoMora'], {
      'monto': '35.50',
      'moneda': 'BOB',
    });
    expect((cuerpos.single['montoAporte'] as Map)['moneda'], 'BOB');
  });

  testWidgets('límite: 100 pasa y 100,01 no deja seguir', (tester) async {
    await montar(tester);
    await tester.enterText(tope, '100,01');
    await tester.pump();
    expect(find.text(pasado), findsOneWidget);
    expect(continuar(tester).onPressed, isNull);
    expect(
      continuar(tester).motivoDeBloqueo,
      'Corregí el tope del recargo o dejalo vacío para seguir.',
    );
    await tester.enterText(tope, '100');
    await tester.pump();
    expect(find.text(pasado), findsNothing);
    await crear(tester);
    expect((cuerpos.single['topeRecargoMora'] as Map)['monto'], '100.00');
  });

  // Un texto que no es un monto no equivale a «sin tope»: crearía el grupo con 100 sin que la persona lo sepa.
  for (final (escrito, motivo) in [
    ('0,00', 'Escribí un monto mayor que cero o dejalo vacío.'),
    ('1.2.3', 'Escribí un monto como 35,50 o dejalo vacío.'),
    ('9' * 40, pasado),
  ]) {
    testWidgets('inválido: «$escrito» se explica y no deja seguir', (
      tester,
    ) async {
      await montar(tester);
      await tester.enterText(tope, escrito);
      await tester.pump();
      expect(find.text(motivo), findsOneWidget);
      expect(continuar(tester).onPressed, isNull);
      await tester.enterText(tope, '');
      await tester.pump();
      expect(find.text(motivo), findsNothing);
      expect(continuar(tester).onPressed, isNotNull);
    });
  }

  testWidgets('lo escrito sigue ahí al ir al paso siguiente y volver', (
    tester,
  ) async {
    await montar(tester);
    await tester.enterText(tope, '35,50');
    await tester.pump();
    await siguientePaso(tester);
    await pasoAnterior(tester);
    expect(tester.widget<EditableText>(tope).controller.text, '35,50');
  });

  testWidgets(
    'rechazo AP-CU20-11: vuelve al campo con el máximo del servidor',
    (tester) async {
      await montar(
        tester,
        rechazo: {
          'codigo': 'AP-CU20-11',
          'mensaje': 'texto del backend que la app no muestra',
          'detalle': {'maximo': '80.00', 'moneda': 'BOB'},
          'trazaId': 'traza-tope',
        },
      );
      await tester.enterText(tope, '90');
      await tester.pump();
      await crear(tester);
      const motivo = 'El máximo es Bs 80,00. Bajá el monto o dejalo vacío.';
      expect(
        find.descendant(
          of: find.byType(CampoTopeDelRecargo),
          matching: find.text(motivo),
        ),
        findsOneWidget,
      );
      expect(find.textContaining('Revisá lo marcado'), findsOneWidget);
      expect(find.textContaining('traza-tope'), findsOneWidget);
      expect(find.textContaining('texto del backend'), findsNothing);
      await tester.enterText(tope, '80');
      await tester.pumpAndSettle();
      expect(find.text(motivo), findsNothing);
    },
  );

  testWidgets('rechazo AP-CU20-11 sin detalle: igual se explica en el campo', (
    tester,
  ) async {
    await montar(
      tester,
      rechazo: {
        'codigo': 'AP-CU20-11',
        'mensaje': 'x',
        'trazaId': 'traza-tope-2',
      },
    );
    await tester.enterText(tope, '90');
    await tester.pump();
    await crear(tester);
    expect(
      find.descendant(
        of: find.byType(CampoTopeDelRecargo),
        matching: find.textContaining('mayor que cero y de hasta 100'),
      ),
      findsOneWidget,
    );
  });

  testWidgets('accesible: el lector oye el nombre, la moneda y el error', (
    tester,
  ) async {
    final semantica = tester.ensureSemantics();
    await montar(tester);
    final nodo = find.bySemanticsLabel(
      RegExp('Tope del recargo por atraso \\(opcional\\)'),
    );
    expect(nodo, findsOneWidget);
    expect(tester.getSemantics(nodo).flagsCollection.isTextField, isTrue);
    await tester.enterText(tope, '150');
    await tester.pump();
    expect(tester.getSemantics(nodo).toString(), contains(pasado));
    semantica.dispose();
  });

  testWidgets('letra al 200 % en 360 px: nada se corta ni desborda', (
    tester,
  ) async {
    await montar(tester, tamano: const Size(360, 740), letra: 2);
    for (final (escrito, texto) in [('', ayuda), ('150', pasado)]) {
      await tester.ensureVisible(tope);
      await tester.enterText(tope, escrito);
      await tester.pumpAndSettle();
      final parrafo = tester.renderObject<dynamic>(
        find.descendant(of: find.text(texto), matching: find.byType(RichText)),
      );
      expect(parrafo.didExceedMaxLines, isFalse, reason: '«$texto» entero');
      expect(tester.takeException(), isNull);
    }
  });
}
