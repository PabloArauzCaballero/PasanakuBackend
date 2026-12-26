import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_unirse.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// Lado de quien recibe la invitación (CU-69), con el rediseño del carril H: tarjetas,
/// importe formateado, casilla del sistema de diseño y barra de acción. Cubre aceptar
/// (con la casilla como condición) y el rechazo del servidor.
const _codigo =
    '12345678-1234-4234-8234-123456789abc.'
    '0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef';

void main() {
  Future<void> montar(
    WidgetTester tester, {
    required dynamic dio,
    bool conSesion = true,
    String codigo = _codigo,
  }) async {
    final almacen = AlmacenEnMemoria();
    if (conSesion) await almacen.guardar('sesion.acceso', 'a.b.c');
    await tester.pumpWidget(
      ProviderScope(
        retry: (r, e) => null,
        overrides: [
          almacenSeguroProvider.overrideWithValue(almacen),
          dioProvider.overrideWithValue(dio),
        ],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: GoRouter(
            routes: [
              GoRoute(
                path: '/',
                builder: (_, _) => PantallaUnirse(codigo: codigo),
              ),
              GoRoute(
                path: '/pasanaku/mi-estado',
                builder: (_, _) => const Text('LLEGÓ A MIS GRUPOS'),
              ),
            ],
          ),
        ),
      ),
    );
    await asentar(tester);
  }

  testWidgets(
    'con sesión muestra el grupo con importe formateado y exige la casilla',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onPost(
        '/grupos/invitaciones/enlace/consultar',
        (s) => s.reply(200, {
          'grupoId': '11111111-1111-4111-8111-111111111111',
          'nombre': 'Pasanaku de prueba',
          'montoAporte': '100.00',
          'moneda': 'BOB',
          'periodicidad': 'MENSUAL',
          'reglamento': 'Aportar a tiempo.',
          'hashReglamento': 'a' * 64,
        }),
        data: Matchers.any,
      );
      await montar(tester, dio: dio);

      expect(find.text('Pasanaku de prueba'), findsOneWidget);
      expect(find.text('Bs 100,00'), findsOneWidget);
      expect(find.text('por mes'), findsOneWidget);
      expect(find.textContaining('MENSUAL'), findsNothing);
      final unirme = find.widgetWithText(Boton, 'Unirme al grupo');
      expect(tester.widget<Boton>(unirme).onPressed, isNull);

      await tester.tap(find.text('Leí y acepto este reglamento'));
      await tester.pump();
      expect(tester.widget<Boton>(unirme).onPressed, isNotNull);
    },
  );

  testWidgets(
    'inválido (309): la invitación no corresponde: explica, ofrece salida y no '
    'reintenta ni dice de quién es',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onPost(
        '/grupos/invitaciones/enlace/consultar',
        (s) => s.reply(422, {
          'codigo': 'AP-CU69-05',
          'mensaje': 'Esa invitacion ya no es valida.',
          'trazaId': 't-1',
        }),
        data: Matchers.any,
      );
      await montar(tester, dio: dio);

      // El servidor contesta AP-CU69-05 si venció, se usó, se anuló o es de otro número.
      expect(find.text('No podés usar esta invitación'), findsOneWidget);
      expect(find.textContaining('sea para otro número'), findsOneWidget);
      expect(find.textContaining('Pedile una nueva'), findsOneWidget);
      expect(find.textContaining('+591'), findsNothing);
      expect(find.text('Reintentar'), findsNothing);
      expect(find.text('Unirme al grupo'), findsNothing);
      expect(find.text('Escanear otro QR'), findsOneWidget);

      await tester.tap(find.text('Ver mis grupos'));
      await tester.pumpAndSettle();
      expect(find.text('LLEGÓ A MIS GRUPOS'), findsOneWidget);
    },
  );

  testWidgets('límite (309): un enlace mal copiado tampoco se reintenta', (
    tester,
  ) async {
    final (:dio, adaptador: _) = dioSimulado();
    await montar(tester, dio: dio, codigo: 'cortado');
    expect(find.text('No podés usar esta invitación'), findsOneWidget);
    expect(find.text('Reintentar'), findsNothing);
  });

  testWidgets(
    'rechazo sin código propio (500): conserva el texto general de verificación',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onPost(
        '/grupos/invitaciones/enlace/consultar',
        (s) => s.reply(500, {
          'codigo': 'AP-XXX-00',
          'mensaje': 'falla',
          'trazaId': 't-2',
        }),
        data: Matchers.any,
      );
      await montar(tester, dio: dio);

      expect(
        find.textContaining('No pudimos verificar la invitación'),
        findsOneWidget,
      );
      expect(find.text('No podés usar esta invitación'), findsNothing);
      expect(find.text('Reintentar'), findsOneWidget);
    },
  );

  testWidgets('sin sesión pide ingresar con el teléfono invitado', (
    tester,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    await montar(tester, dio: dio, conSesion: false);
    expect(find.textContaining('Ingresá con el teléfono'), findsOneWidget);
    expect(find.text('Ingresar'), findsOneWidget);
    expect(find.text('Crear cuenta'), findsOneWidget);
  });
}
