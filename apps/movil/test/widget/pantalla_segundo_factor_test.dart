import 'dart:convert';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_segundo_factor.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _factor = '55555555-5555-4555-8555-555555555555';
const _semilla = 'JBSWY3DPEHPK3PXP';

/// dec11 lote8 · inscribir el segundo factor (a donde lleva «Activar mi segundo factor» en el retiro).
void main() {
  late List<({String ruta, Map<String, dynamic> cuerpo})> pedidos;

  Future<void> montar(
    WidgetTester tester, {
    int? rechazoAlIniciar,
    String codigoDeRechazo = 'AP-CU04-09',
    int? rechazoAlConfirmar,
    String confirmacion = 'AP-CU04-04',
  }) async {
    tester.view.physicalSize = const Size(412, 1800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    pedidos = [];
    final (:dio, :adaptador) = dioSimulado();
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          final d = o.data;
          pedidos.add((
            ruta: o.path,
            cuerpo: d == null
                ? <String, dynamic>{}
                : Map<String, dynamic>.from(
                    (d is String ? jsonDecode(d) : d) as Map,
                  ),
          ));
          h.next(o);
        },
      ),
    );
    adaptador
      ..onPost(
        '/sesion/factores/totp',
        (s) => rechazoAlIniciar != null
            ? s.reply(rechazoAlIniciar, {
                'codigo': codigoDeRechazo,
                'mensaje': 'x',
                'trazaId': 't',
              })
            : s.reply(201, {
                'factorId': _factor,
                'semilla': _semilla,
                'uriOtpauth': 'otpauth://totp/AportaYa:prueba?secret=$_semilla',
              }),
      )
      ..onPost(
        '/sesion/factores/totp/$_factor/confirmacion',
        (s) => rechazoAlConfirmar != null
            ? s.reply(rechazoAlConfirmar, {
                'codigo': confirmacion,
                'mensaje': 'x',
                'trazaId': 't',
              })
            : s.reply(200, {
                'factorId': _factor,
                'confirmadoEn': '2026-12-10T12:00:00Z',
              }),
      );
    await tester.pumpWidget(conApp(const PantallaSegundoFactor(), dio: dio));
    await tester.pump();
  }

  Future<void> escribir(WidgetTester tester, String codigo) async {
    await tester.enterText(
      find
          .descendant(
            of: find.byType(CampoOTP),
            matching: find.byType(TextField),
          )
          .first,
      codigo,
    );
    await asentar(tester);
  }

  testWidgets(
    'correcto: pide la clave, muestra la semilla una vez, confirma y queda activo',
    (tester) async {
      await montar(tester);
      await tester.tap(find.widgetWithText(FilledButton, 'Empezar'));
      await asentar(tester);
      expect(find.text(_semilla), findsOneWidget);
      await escribir(tester, '123456');
      expect(pedidos.map((p) => p.ruta), [
        '/sesion/factores/totp',
        '/sesion/factores/totp/$_factor/confirmacion',
      ]);
      expect(pedidos.last.cuerpo['codigo'], '123456');
      expect(find.text('Tu segundo factor está activo'), findsOneWidget);
      // La semilla se suelta de la memoria y de la pantalla.
      expect(find.text(_semilla), findsNothing);
    },
  );

  testWidgets(
    'límite: un código equivocado se puede reintentar con la misma clave',
    (tester) async {
      await montar(tester, rechazoAlConfirmar: 422);
      await tester.tap(find.widgetWithText(FilledButton, 'Empezar'));
      await asentar(tester);
      await escribir(tester, '000000');
      expect(find.text('Ese código no es el correcto'), findsOneWidget);
      expect(find.text(_semilla), findsOneWidget);
      expect(find.byType(CampoOTP), findsOneWidget);
    },
  );

  testWidgets(
    'inválido: si ya tiene un factor (AP-CU04-09) lo dice y no ofrece otro',
    (tester) async {
      await montar(tester, rechazoAlIniciar: 422);
      await tester.tap(find.widgetWithText(FilledButton, 'Empezar'));
      await asentar(tester);
      expect(find.text('Ya tenés un segundo factor'), findsOneWidget);
      expect(find.text(_semilla), findsNothing);
      expect(
        tester
            .widget<FilledButton>(find.widgetWithText(FilledButton, 'Empezar'))
            .onPressed,
        isNull,
      );
    },
  );

  testWidgets(
    'inválido: un enrolamiento que ya no existe (AP-CU04-08) pide empezar de nuevo',
    (tester) async {
      await montar(tester, rechazoAlConfirmar: 422, confirmacion: 'AP-CU04-08');
      await tester.tap(find.widgetWithText(FilledButton, 'Empezar'));
      await asentar(tester);
      await escribir(tester, '123456');
      expect(find.text('Este paso ya no sirve'), findsOneWidget);
      expect(find.widgetWithText(FilledButton, 'Empezar'), findsOneWidget);
    },
  );
}
