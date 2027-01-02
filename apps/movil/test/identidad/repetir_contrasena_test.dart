import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/clave_del_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/pasos_alta/paso_clave_al_final.dart';
import 'package:aportaya_movil/pantallas/identidad/pasos_alta/paso_cuenta.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_alta.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// H6 (CORR-B, 2026-12-04), pedido de Pablo: «debe pedir repetir la contraseña y
/// mostrarlas dos veces, de modo que el usuario pueda repetirla y validar que es la
/// contraseña correcta». En el paso 1 y en la clave al final del «continuar».
const _clave = 'Mar-de-nubes-27';

Finder _campo(String etiqueta) => find.descendant(
  of: find.bySemanticsLabel(RegExp('^$etiqueta')),
  matching: find.byType(TextField),
);

/// El primer paso pregunta al entrar por dónde se puede confirmar (ADR-100): esa consulta no envía nada.
bool _deAlta(String ruta) => ruta != '/usuarios/verificaciones/canales';

void main() {
  group('la regla', () {
    test('correcto: iguales, sin error', () {
      expect(errorDeClaveRepetida(_clave, _clave), isNull);
    });
    test(
      'límite: vacía pide repetirla; distinta por una mayúscula no pasa',
      () {
        expect(
          errorDeClaveRepetida(_clave, ''),
          TextosDelAlta.claveRepetidaFalta,
        );
        expect(
          errorDeClaveRepetida(_clave, 'mar-de-nubes-27'),
          TextosDelAlta.claveNoCoincide,
        );
      },
    );
    test('inválido: con un espacio de más tampoco coincide', () {
      expect(
        errorDeClaveRepetida(_clave, '$_clave '),
        TextosDelAlta.claveNoCoincide,
      );
    });
  });

  Future<(ProviderContainer, List<String>)> montar(
    WidgetTester tester,
    Widget paso,
  ) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    final pedidos = <String>[];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          pedidos.add(o.path);
          h.next(o);
        },
      ),
    );
    adaptador.onPost(
      '/usuarios/verificaciones/correo',
      (s) => s.reply(202, {
        'verificacionId': 'dddddddd-0000-4000-8000-0000000000c1',
        'destinoEnmascarado': 'pe***@example.invalid',
        'expiraEn': '2099-01-01T00:00:00Z',
      }),
      data: Matchers.any,
    );
    final c = ProviderContainer(
      retry: (r, e) => null,
      overrides: [
        dioProvider.overrideWithValue(dio),
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
      ],
    );
    addTearDown(c.dispose);
    c
        .read(altaProvider.notifier)
        .actualizarDatos(
          const DatosPersonales(
            telefono: '+59178123456',
            correo: 'persona.sintetica@example.invalid',
          ),
        );
    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: c,
        child: MaterialApp(
          theme: temaDesde(Tokens.claro, Brightness.light),
          home: Scaffold(body: SingleChildScrollView(child: paso)),
        ),
      ),
    );
    await tester.pumpAndSettle();
    return (c, pedidos);
  }

  Future<void> continuar(WidgetTester tester) async {
    final boton = find.text('Continuar');
    await tester.ensureVisible(boton);
    await tester.tap(boton);
    await tester.pumpAndSettle();
  }

  for (final (nombre, paso) in [
    ('paso 1', const PasoCuenta()),
    ('clave al final', const PasoClaveAlFinal()),
  ]) {
    group(nombre, () {
      testWidgets('muestra los dos campos, cada uno con su ojo', (
        tester,
      ) async {
        await montar(tester, paso);
        expect(_campo(TextosDelAlta.claveNueva), findsOneWidget);
        expect(_campo(TextosDelAlta.claveRepetida), findsOneWidget);
        // R-B-05: cada ojo con su propio nombre accesible.
        expect(find.byTooltip('Mostrar contraseña'), findsOneWidget);
        expect(
          find.byTooltip('Mostrar ${TextosDelAlta.claveRepetidaOjo}'),
          findsOneWidget,
        );
      });

      testWidgets('si no coinciden no avanza y el error va en «Repetí la '
          'contraseña», que queda enfocado', (tester) async {
        final (c, pedidos) = await montar(tester, paso);
        await tester.enterText(_campo(TextosDelAlta.claveNueva), _clave);
        await tester.enterText(
          _campo(TextosDelAlta.claveRepetida),
          'Mar-de-nubes-72',
        );
        await continuar(tester);

        expect(find.text(TextosDelAlta.claveNoCoincide), findsOneWidget);
        // El error está dentro del campo de la repetición, no en el de arriba.
        expect(
          find.descendant(
            of: find.bySemanticsLabel(
              RegExp('^${TextosDelAlta.claveRepetida}'),
            ),
            matching: find.text(TextosDelAlta.claveNoCoincide),
          ),
          findsOneWidget,
        );
        final repetida = tester.widget<TextField>(
          _campo(TextosDelAlta.claveRepetida),
        );
        expect(repetida.focusNode?.hasFocus, isTrue);
        expect(pedidos.where(_deAlta), isEmpty);
        expect(c.read(altaProvider).paso, PasoAlta.cuenta);
        // La clave al final solo se fija al avanzar.
        if (paso is PasoClaveAlFinal) {
          expect(c.read(altaProvider).contrasena, isEmpty);
        }
      });

      testWidgets('sin repetirla tampoco avanza', (tester) async {
        final (_, pedidos) = await montar(tester, paso);
        await tester.enterText(_campo(TextosDelAlta.claveNueva), _clave);
        await continuar(tester);

        expect(find.text(TextosDelAlta.claveRepetidaFalta), findsOneWidget);
        expect(pedidos.where(_deAlta), isEmpty);
      });

      testWidgets('iguales: avanza', (tester) async {
        final (c, pedidos) = await montar(tester, paso);
        await tester.enterText(_campo(TextosDelAlta.claveNueva), _clave);
        await tester.enterText(_campo(TextosDelAlta.claveRepetida), _clave);
        await continuar(tester);

        expect(find.text(TextosDelAlta.claveNoCoincide), findsNothing);
        expect(c.read(altaProvider).contrasena, _clave);
        if (paso is PasoCuenta) {
          // Pide el código una vez (después guarda el borrador).
          expect(
            pedidos.where((p) => p == '/usuarios/verificaciones/correo'),
            hasLength(1),
          );
          expect(c.read(altaProvider).paso, PasoAlta.correo);
        }
      });
    });
  }
}
