import 'dart:convert';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_unirse_al_grupo.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// UX-M-05 (enlace) y UX-M-13: quien abre `/g/<código>`. Un enlace vencido o anulado
/// (`AP-CU69-11`, grupos.yaml) tiene su propio estado, sin «Volver a intentar»; un 5xx
/// sigue con reintento. La invitación muestra lo que el contrato trae y dice qué falta.
/// El servidor es un doble (http_mock_adapter) y los datos son sintéticos.
const _grupo = 'c6900000-0000-4000-8000-0000000000e1';
const _codigo =
    'c6900000-0000-4000-8000-0000000000e2.'
    'abababababababababababababababababababababababababababababababab';
const _consultar = '/grupos/enlace-del-grupo/consultar';
const _solicitudes = '/grupos/enlace-del-grupo/solicitudes';
const _yaNoSirve = 'Este enlace ya no sirve';
const _reintentar = 'Volver a intentar';

String _token() {
  String parte(Object v) =>
      base64Url.encode(utf8.encode(jsonEncode(v))).replaceAll('=', '');
  return '${parte({'alg': 'none'})}.${parte({
    'sub': 'b8000000-0000-4000-8000-000000000088',
    'permisos': ['BILLETERA_VER'],
  })}.';
}

Map<String, Object?> _detalle() => {
  'grupoId': _grupo,
  'nombre': 'Pasanaku del barrio',
  'montoAporte': '500.00',
  'moneda': 'BOB',
  'periodicidad': 'MENSUAL',
  'cuposLibres': 2,
  'expiraEn': DateTime.now()
      .toUtc()
      .add(const Duration(days: 7))
      .toIso8601String(),
};

void _rechazo(DioAdapter a, String ruta, int estado, String codigo) => a.onPost(
  ruta,
  (s) => s.reply(estado, {'codigo': codigo, 'mensaje': 'x', 'trazaId': 't'}),
  data: Matchers.any,
);

void main() {
  Future<List<String>> montar(
    WidgetTester tester,
    Dio dio, {
    String codigo = _codigo,
  }) async {
    final visitadas = <String>[];
    final sesion = Sesion(AlmacenEnMemoria());
    await sesion.abrir(acceso: _token());
    addTearDown(sesion.dispose);
    tester.view.physicalSize = const Size(412, 1800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final enrutador = GoRouter(
      routes: [
        GoRoute(
          path: '/',
          builder: (c, s) => PantallaUnirseAlGrupo(codigo: codigo),
        ),
        GoRoute(
          path: '/pasanaku/escanear',
          builder: (c, s) {
            visitadas.add(s.uri.path);
            return const Scaffold(body: Text('destino-escanear'));
          },
        ),
      ],
    );
    await tester.pumpWidget(
      ProviderScope(
        retry: (_, _) => null,
        overrides: [
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(dio),
          sesionProvider.overrideWithValue(sesion),
        ],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: enrutador,
        ),
      ),
    );
    await asentar(tester);
    return visitadas;
  }

  group('UX-M-05 · el enlace que ya no sirve', () {
    testWidgets('inválido: 422 AP-CU69-11 al abrirlo tiene su estado, sin '
        'reintento, y ofrece escanear otro QR', (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      _rechazo(adaptador, _consultar, 422, 'AP-CU69-11');
      final visitadas = await montar(tester, dio);
      expect(find.text(_yaNoSirve), findsOneWidget);
      expect(find.text('Pedile uno nuevo a quien organiza.'), findsOneWidget);
      expect(find.text(_reintentar), findsNothing);
      expect(find.textContaining('Algo salió mal'), findsNothing);
      await tester.tap(find.text('Escanear otro QR'));
      await asentar(tester);
      expect(visitadas, ['/pasanaku/escanear']);
    });

    testWidgets('inválido: un 5xx no es el enlace, sigue con reintento', (
      tester,
    ) async {
      final (:dio, :adaptador) = dioSimulado();
      _rechazo(adaptador, _consultar, 503, 'AP-GW-503');
      await montar(tester, dio);
      expect(find.text(_reintentar), findsOneWidget);
      expect(find.text(_yaNoSirve), findsNothing);
      expect(find.text('Escanear otro QR'), findsNothing);
    });

    testWidgets('límite: un código con otra forma no se consulta y ya no sirve', (
      tester,
    ) async {
      // Sin respuesta para `consultar`: si la pantalla llamara, el doble fallaría y
      // aparecería el reintento.
      final (:dio, adaptador: _) = dioSimulado();
      await montar(tester, dio, codigo: 'no-es-un-codigo');
      expect(find.text(_yaNoSirve), findsOneWidget);
      expect(find.text(_reintentar), findsNothing);
    });

    testWidgets('límite: vence mientras se lee; al pedir, el mismo estado', (
      tester,
    ) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onPost(
        _consultar,
        (s) => s.reply(200, _detalle()),
        data: Matchers.any,
      );
      _rechazo(adaptador, _solicitudes, 422, 'AP-CU69-11');
      await montar(tester, dio);
      await tester.tap(find.text('Pedir unirme'));
      await asentar(tester);
      expect(find.text(_yaNoSirve), findsOneWidget);
      expect(find.text('Pedir unirme'), findsNothing);
    });

    for (final (codigo, texto) in [
      ('AP-CU68-99', 'no acepta tu pedido'),
      ('AP-CU68-03', 'pide una etapa de confianza más alta'),
      ('AP-CU68-04', 'Ya no quedan cupos libres'),
    ]) {
      testWidgets('inválido: una regla del grupo ($codigo) no se muestra '
          'como «algo salió mal de nuestro lado»', (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onPost(
          _consultar,
          (s) => s.reply(200, _detalle()),
          data: Matchers.any,
        );
        _rechazo(adaptador, _solicitudes, 422, codigo);
        await montar(tester, dio);
        await tester.tap(find.text('Pedir unirme'));
        await asentar(tester);
        expect(find.textContaining(texto), findsOneWidget);
        expect(find.textContaining('Algo salió mal'), findsNothing);
      });
    }
  });

  group('UX-M-13 · lo que la invitación dice y lo que no', () {
    testWidgets(
      'correcto: aporte, cada cuánto, cupos, vigencia y qué falta saber',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onPost(
          _consultar,
          (s) => s.reply(200, _detalle()),
          data: Matchers.any,
        );
        await montar(tester, dio);
        expect(find.text('Aporte de Bs 500,00 · mensual'), findsOneWidget);
        expect(find.text('Quedan 2 cupos libres'), findsOneWidget);
        expect(
          find.textContaining('Esta invitación sirve hasta el'),
          findsOneWidget,
        );
        expect(
          find.textContaining('cuántos turnos tiene el grupo'),
          findsOneWidget,
        );
        // Sin cupos totales en el contrato no hay total del compromiso: no se inventa.
        expect(find.textContaining('en total'), findsNothing);
      },
    );
  });
}
