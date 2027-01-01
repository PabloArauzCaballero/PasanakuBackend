import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_recargar.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:aportaya_movil/pantallas/billetera/textos_de_duda.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';

const cuenta = '11111111-1111-4111-8111-111111111111';

/// Cargar y retirar cuando el servidor frena por exceso de pedidos (429) o el servicio
/// está apagado (503). Todo contra un DOBLE declarado (regla 65): no es el servidor real.
void main() {
  const casos = {429: 'AP-LIM-01', 503: 'AP-GW-503'};
  // Lo que lee la persona en cada caso. El 429 no tiene texto propio: cae en el genérico.
  const textos = {
    429: 'Algo salió mal de nuestro lado. Probá de nuevo en un momento.',
    503:
        'El servicio no está disponible en este momento. No es tu conexión ni '
        'tus datos: probá de nuevo en unos minutos.',
  };
  Map<String, dynamic> rechazo(String codigo) => {
    'codigo': codigo,
    'mensaje': 'texto crudo del servidor',
    'trazaId': 'traza-doble',
  };

  /// Las claves de idempotencia de cada POST a [ruta].
  List<String?> anotarClaves(Dio dio, String ruta) {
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
    return claves;
  }

  for (final MapEntry(key: estado, value: codigo) in casos.entries) {
    testWidgets('cargar · $estado: lo dice, sin QR, y reintenta igual', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(412, 1800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final (:dio, :adaptador) = dioSimulado();
      final claves = anotarClaves(dio, '/billetera/recargas');
      adaptador
        ..onPost(
          '/billetera/cotizaciones',
          (s) => s.reply(
            200,
            ejemplo('nucleo-financiero', 'cotizarOperacion', 'ok')['cuerpo'],
          ),
        )
        ..onPost(
          '/billetera/recargas',
          (s) => s.reply(estado, rechazo(codigo)),
        );
      await tester.pumpWidget(
        conApp(const PantallaRecargar(cuentaId: cuenta), dio: dio),
      );
      await tester.pump();
      await teclearMonto(tester, '1.240,00');
      await tester.pump();
      await tester.tap(
        find.widgetWithText(FilledButton, 'Ver cuánto se acredita'),
      );
      await asentar(tester);
      final generar = find.widgetWithText(FilledButton, 'Generar QR');
      await tester.tap(generar);
      await asentar(tester);

      expect(find.byType(EstadoError), findsOneWidget);
      expect(find.text('texto crudo del servidor'), findsNothing);
      for (final MapEntry(key: otro, value: texto) in textos.entries) {
        expect(
          find.text(texto),
          otro == estado ? findsOneWidget : findsNothing,
        );
      }
      expect(generar, findsOneWidget);

      await tester.ensureVisible(generar);
      await tester.tap(generar);
      await asentar(tester);
      expect(claves, hasLength(2));
      expect(claves.first, isNotNull);
      expect(claves.last, claves.first);
    });

    testWidgets('retirar · $estado: no lo da por pedido', (tester) async {
      tester.view.physicalSize = const Size(412, 1800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final (:dio, :adaptador) = dioSimulado();
      final claves = anotarClaves(dio, '/billetera/retiros');
      conRetiroDisponible(adaptador);
      conSegundoFactor(adaptador);
      adaptador.onPost(
        '/billetera/retiros',
        (s) => s.reply(estado, rechazo(codigo)),
      );
      await tester.pumpWidget(
        conApp(const PantallaRetirar(cuentaId: cuenta), dio: dio),
      );
      await asentar(tester);
      await llegarAlCodigo(tester);
      await escribirCodigo(tester);

      expect(claves, hasLength(1));
      expect(find.text('Retiro solicitado'), findsNothing);
      expect(find.text('texto crudo del servidor'), findsNothing);
      // 429 es anterior a ejecutar; un 503 deja la duda y se dice.
      expect(
        find.text(TextosDeDuda.retiroEnDuda),
        estado == 503 ? findsOneWidget : findsNothing,
      );
      if (estado == 429) expect(find.byType(EstadoError), findsOneWidget);
    });
  }
}
