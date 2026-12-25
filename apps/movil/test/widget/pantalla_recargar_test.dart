import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_recargar.dart';

const cuenta = '11111111-1111-4111-8111-111111111111';
const ruta = '/billetera/recargas';

/// CU-10 — el gate propio del carril: toda operación de dinero envía clave de
/// idempotencia y bloquea el botón, probado con doble toque real. Se escribe un
/// monto válido y se toca «Recargar» DOS veces seguidas sin esperar entre medio; el
/// botón queda `cargando` desde el primer toque (`Boton.cargando`), así que solo
/// UNA petición sale al servidor y con la MISMA clave de idempotencia.
void main() {
  testWidgets(
    'doble toque en la recarga: una sola petición, la misma clave de idempotencia',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onPost(
        '/billetera/cotizaciones',
        (s) => s.reply(
          200,
          ejemplo('nucleo-financiero', 'cotizarOperacion', 'ok')['cuerpo'],
        ),
      );

      var llamadas = 0;
      final claves = <String?>[];
      final clavesDeCotizar = <String?>[];
      dio.interceptors.add(
        InterceptorsWrapper(
          onRequest: (options, handler) {
            if (options.method == 'POST' && options.path == ruta) {
              llamadas++;
              claves.add(options.headers['Idempotency-Key'] as String?);
            }
            if (options.path == '/billetera/cotizaciones') {
              clavesDeCotizar.add(
                options.headers['Idempotency-Key'] as String?,
              );
            }
            handler.next(options);
          },
        ),
      );

      adaptador.onPost(
        ruta,
        (s) => s.reply(
          201,
          ejemplo('nucleo-financiero', 'solicitarRecarga', 'ok')['cuerpo'],
          delay: const Duration(milliseconds: 200),
        ),
      );

      await tester.pumpWidget(
        conApp(const PantallaRecargar(cuentaId: cuenta), dio: dio),
      );
      await tester.pump();

      // Un importe válido: sin él el botón queda deshabilitado.
      await teclearMonto(tester, '1.240,00');
      await tester.pump();

      await tester.tap(
        find.widgetWithText(FilledButton, 'Ver cuánto se acredita'),
      );
      await asentar(tester);
      final boton = find.widgetWithText(FilledButton, 'Generar QR');
      await tester.tap(boton);
      await tester
          .pump(); // primer toque: arranca el envío, el botón queda cargando
      await tester.tap(boton); // segundo toque, inmediato: ya está bloqueado
      await tester.pump();

      await asentar(tester);

      expect(
        llamadas,
        1,
        reason: 'el doble toque no puede crear dos órdenes de recarga',
      );
      expect(claves, hasLength(1));
      expect(claves.single, isNotNull);
      // H5.S1.M5: cotizar y solicitar son el mismo intento, con la misma clave.
      expect(clavesDeCotizar, hasLength(1));
      expect(clavesDeCotizar.single, claves.single);
      expect(find.text('Tu recarga quedó en camino.'), findsOneWidget);
      expect(
        find.text('Te avisamos cuando el banco la confirme.'),
        findsOneWidget,
      );
    },
  );

  for (final (disponibles, avisos) in [(false, 1), (true, 0)]) {
    testWidgets(
      'antes de cargar se avisa si no se puede sacar ($disponibles)',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onPost(
          '/billetera/cotizaciones',
          (s) => s.reply(200, {
            ...ejemplo('nucleo-financiero', 'cotizarOperacion', 'ok')['cuerpo']
                as Map<String, dynamic>,
            'salidasDisponibles': disponibles,
          }),
        );
        await tester.pumpWidget(
          conApp(const PantallaRecargar(cuentaId: cuenta), dio: dio),
        );
        await tester.pump();
        await teclearMonto(tester, '150,00');
        await tester.pump();
        await tester.tap(
          find.widgetWithText(FilledButton, 'Ver cuánto se acredita'),
        );
        await asentar(tester);
        expect(
          find.text(
            'Por ahora no podés sacar dinero de esta billetera',
            skipOffstage: false,
          ),
          findsNWidgets(avisos),
        );
        // Cargar sigue siendo su decisión.
        expect(find.widgetWithText(FilledButton, 'Generar QR'), findsOneWidget);
      },
    );
  }

  testWidgets(
    'con QR en la orden, la pantalla muestra el QR en vez del reloj de arena',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onPost(
        '/billetera/cotizaciones',
        (s) => s.reply(
          200,
          ejemplo('nucleo-financiero', 'cotizarOperacion', 'ok')['cuerpo'],
        ),
      );
      adaptador.onPost(ruta, (s) => s.reply(201, recargaConQrVigente()));
      adaptador.onGet(
        '/billetera/$cuenta/saldo',
        (s) => s.reply(
          200,
          ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
        ),
      );

      await tester.pumpWidget(
        conApp(const PantallaRecargar(cuentaId: cuenta), dio: dio),
      );
      await tester.pump();
      await teclearMonto(tester, '150,00');
      await tester.pump();
      await tester.tap(
        find.widgetWithText(FilledButton, 'Ver cuánto se acredita'),
      );
      await asentar(tester);
      await tester.tap(find.widgetWithText(FilledButton, 'Generar QR'));
      await asentar(tester);

      expect(
        find.bySemanticsLabel('Código QR para pagar tu recarga'),
        findsOneWidget,
      );
      expect(find.text('QR de prueba'), findsOneWidget);
      expect(find.text('Simular pago'), findsOneWidget);
      expect(find.text('Tu recarga quedó en camino.'), findsNothing);
    },
  );

  // CORR-A H1 (2026-12-04): la orden vivía en un proveedor global que no se liberaba. Al
  // volver a «Recargar» reaparecía el QR de la recarga anterior —ya pagada o vencida— con
  // «Simular pago» otra vez, y no había forma de empezar una recarga nueva.
  testWidgets(
    'volver a entrar a Recargar empieza una recarga nueva, no muestra la orden anterior',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onPost(
        '/billetera/cotizaciones',
        (s) => s.reply(
          200,
          ejemplo('nucleo-financiero', 'cotizarOperacion', 'ok')['cuerpo'],
        ),
      );
      adaptador.onPost(ruta, (s) => s.reply(201, recargaConQrVigente()));
      adaptador.onGet(
        '/billetera/$cuenta/saldo',
        (s) => s.reply(
          200,
          ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
        ),
      );

      await tester.pumpWidget(conApp(const _Billetera(), dio: dio));
      await tester.tap(find.text('Ir a recargar'));
      await asentar(tester);
      await teclearMonto(tester, '150,00');
      await tester.pump();
      await tester.tap(
        find.widgetWithText(FilledButton, 'Ver cuánto se acredita'),
      );
      await asentar(tester);
      await tester.tap(find.widgetWithText(FilledButton, 'Generar QR'));
      await asentar(tester);
      expect(find.text('Simular pago'), findsOneWidget);

      // Sale de la pantalla y vuelve a entrar.
      Navigator.of(tester.element(find.text('Simular pago'))).pop();
      await asentar(tester);
      await tester.tap(find.text('Ir a recargar'));
      await asentar(tester);

      expect(
        find.text('Simular pago'),
        findsNothing,
        reason: 'la orden anterior no puede reaparecer al volver',
      );
      expect(
        find.widgetWithText(FilledButton, 'Ver cuánto se acredita'),
        findsOneWidget,
      );
      expect(find.text('Monto a cargar'), findsOneWidget);
    },
  );
}

/// La billetera mínima desde la que se abre «Recargar», como hace la ruta real.
class _Billetera extends StatelessWidget {
  const _Billetera();

  @override
  Widget build(BuildContext context) => Scaffold(
    body: Center(
      child: TextButton(
        onPressed: () => Navigator.of(context).push(
          MaterialPageRoute<void>(
            builder: (_) => const PantallaRecargar(cuentaId: cuenta),
          ),
        ),
        child: const Text('Ir a recargar'),
      ),
    ),
  );
}
