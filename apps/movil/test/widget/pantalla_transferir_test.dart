import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_transferir.dart';

const cuenta = '11111111-1111-4111-8111-111111111111';
const ruta = '/billetera/transferencias';

/// H6.S1.M4 · Transferir: el contacto lleva avatar, el resumen se confirma en una hoja y
/// cerrar la hoja no envía nada. Correcto, límite (cancelar) e inválido (sin datos).
void main() {
  Future<(Dio, List<String?>)> montar(WidgetTester tester) async {
    // Un teléfono alto: el teclado propio y el botón fijo caben sin taparse.
    tester.view.physicalSize = const Size(412, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    final claves = <String?>[];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.method == 'POST' && o.path == ruta) {
            claves.add(o.headers['Idempotency-Key'] as String?);
          }
          h.next(o);
        },
      ),
    );
    adaptador.onPost(
      ruta,
      (s) => s.reply(
        201,
        ejemplo('nucleo-financiero', 'transferirSaldo', 'ok')['cuerpo'],
      ),
    );
    await tester.pumpWidget(
      conApp(const PantallaTransferir(cuentaOrigenId: cuenta), dio: dio),
    );
    await tester.pump();
    return (dio, claves);
  }

  Future<void> llenar(WidgetTester tester) async {
    await teclearMonto(tester, '25,50');
    await tester.enterText(find.byType(TextField).at(1), 'maria.lopez');
    await tester.enterText(find.byType(TextField).at(2), 'Almuerzo');
    await tester.pump();
  }

  testWidgets(
    'correcto: el contacto muestra avatar y la hoja resume antes de enviar',
    (tester) async {
      final (_, claves) = await montar(tester);
      expect(find.text('Todavía no elegiste a quién'), findsOneWidget);
      await llenar(tester);
      expect(find.text('maria.lopez'), findsWidgets);
      expect(find.text('M'), findsOneWidget);
      await tester.tap(find.widgetWithText(FilledButton, 'Transferir'));
      await tester.pumpAndSettle();
      expect(find.text('Revisá antes de transferir'), findsOneWidget);
      expect(find.text('Almuerzo'), findsWidgets);
      expect(claves, isEmpty, reason: 'la hoja se muestra antes de enviar');
      await tester.tap(find.text('Confirmar transferencia'));
      await asentar(tester);
      expect(claves, hasLength(1));
      expect(claves.single, isNotEmpty);
      expect(find.text('Transferencia hecha'), findsOneWidget);
    },
  );

  testWidgets('límite: cancelar la hoja no envía nada y conserva lo escrito', (
    tester,
  ) async {
    final (_, claves) = await montar(tester);
    await llenar(tester);
    await tester.tap(find.widgetWithText(FilledButton, 'Transferir'));
    await tester.pumpAndSettle();
    await tester.tapAt(const Offset(10, 10));
    await tester.pumpAndSettle();
    expect(find.text('Revisá antes de transferir'), findsNothing);
    expect(claves, isEmpty);
    expect(find.text('25,5'), findsNothing);
    expect(find.text('maria.lopez'), findsWidgets);
  });

  testWidgets('inválido: sin destino el botón no abre la hoja', (tester) async {
    await montar(tester);
    await teclearMonto(tester, '10');
    await tester.pump();
    final boton = tester.widget<FilledButton>(
      find.widgetWithText(FilledButton, 'Transferir'),
    );
    expect(boton.onPressed, isNull);
    expect(find.text('Revisá antes de transferir'), findsNothing);
  });
}
