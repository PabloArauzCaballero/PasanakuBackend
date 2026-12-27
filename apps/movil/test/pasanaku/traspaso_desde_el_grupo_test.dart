import 'dart:convert';

import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/seccion_del_grupo.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// CORR-C (H3): el mercado de turnos tiene que verse DESDE el grupo. La puerta del
/// traspaso (CU-64) había quedado fuera del árbol cuando se retiró la subasta
/// (`d445f620e`). El servidor es un doble del contrato `obtenerDetalleDelGrupo`;
/// nombres e identificadores son SINTÉTICOS.
const _grupo = 'c6900000-0000-4000-8000-0000000000f1';
const _miCupo = 'c6900000-0000-4000-8000-0000000000a1';
const _otroCupo = 'c6900000-0000-4000-8000-0000000000a2';

Map<String, dynamic> _integrante(
  int n,
  String cupo,
  String estado, {
  bool yo = false,
}) => {
  'numero': n,
  'cupoId': cupo,
  'nombre': yo ? 'Rosa Quispe' : 'Juan Mamani',
  'estado': estado,
  'esOrganizador': false,
  'soyYo': yo,
};

Map<String, dynamic> _detalle(
  List<Map<String, dynamic>> integrantes, {
  String estado = 'CONFORMADO',
  bool debeFirmar = false,
}) => {
  'traspasoDisponible': true,
  'grupoId': _grupo,
  'nombre': 'Pasanaku del barrio',
  'estado': estado,
  'montoAporte': '500.00',
  'moneda': 'BOB',
  'periodicidad': 'MENSUAL',
  'cuposTotales': 2,
  'cuposOcupados': 2,
  'soyOrganizador': false,
  'debeFirmar': debeFirmar,
  'integrantes': integrantes,
};

String _token() {
  String parte(Object v) =>
      base64Url.encode(utf8.encode(jsonEncode(v))).replaceAll('=', '');
  return '${parte({'alg': 'none'})}.${parte({
    'sub': 'b8000000-0000-4000-8000-000000000088',
    'permisos': ['BILLETERA_VER'],
  })}.';
}

Future<GoRouter> _montar(WidgetTester tester, Dio dio) async {
  final sesion = Sesion(AlmacenEnMemoria());
  await sesion.abrir(acceso: _token());
  addTearDown(sesion.dispose);
  tester.view.physicalSize = const Size(412, 2000);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final enrutador = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (c, s) => const Scaffold(
          body: SingleChildScrollView(child: SeccionDelGrupo(grupoId: _grupo)),
        ),
      ),
      GoRoute(
        path: '/pasanaku/grupos/:g/cupos/:c/traspaso',
        builder: (c, s) =>
            Scaffold(body: Text('traspaso ${s.pathParameters['c']}')),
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
  return enrutador;
}

void main() {
  testWidgets(
    'titular de un cupo: ve «Traspasar mi cupo» y abre el de SU cupo',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/grupos/$_grupo/detalle',
        (s) => s.reply(
          200,
          _detalle([
            _integrante(1, _otroCupo, 'FIRMADO'),
            _integrante(2, _miCupo, 'FIRMADO', yo: true),
          ]),
        ),
      );
      final enrutador = await _montar(tester, dio);
      final puerta = find.byKey(const ValueKey('traspasar-mi-cupo'));
      expect(puerta, findsOneWidget);
      expect(find.text('Traspasar mi cupo'), findsOneWidget);
      await tester.ensureVisible(puerta);
      await tester.tap(puerta);
      await asentar(tester);
      expect(find.text('traspaso $_miCupo'), findsOneWidget);
      expect(
        enrutador.state.uri.path,
        '/pasanaku/grupos/$_grupo/cupos/$_miCupo/traspaso',
      );
    },
  );

  testWidgets('sin cupo propio en el grupo: la puerta no aparece', (
    tester,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet(
      '/grupos/$_grupo/detalle',
      (s) => s.reply(200, _detalle([_integrante(1, _otroCupo, 'FIRMADO')])),
    );
    await _montar(tester, dio);
    expect(find.text('Juan Mamani'), findsOneWidget);
    expect(find.byKey(const ValueKey('traspasar-mi-cupo')), findsNothing);
  });

  testWidgets('el detalle falla: hay error accionable y no hay puerta', (
    tester,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet('/grupos/$_grupo/detalle', (s) => s.reply(500, {}));
    await _montar(tester, dio);
    // R-C-07: el error se muestra con su acción (reintentar), no una pantalla vacía.
    expect(find.byType(EstadoError), findsOneWidget);
    expect(find.byKey(const ValueKey('traspasar-mi-cupo')), findsNothing);
  });

  // R-C-01: CU-64 solo traspasa un cupo OCUPADO (TraspasoAdmisible.java:27). Un caso por
  // estado donde la puerta llevaría a un AP-CU64-01 seguro.
  testWidgets('mi cupo RESERVADO (falta firmar): la puerta no aparece', (
    tester,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet(
      '/grupos/$_grupo/detalle',
      (s) => s.reply(
        200,
        _detalle([
          _integrante(1, _otroCupo, 'FIRMADO'),
          _integrante(2, _miCupo, 'PENDIENTE_FIRMA', yo: true),
        ], debeFirmar: true),
      ),
    );
    await _montar(tester, dio);
    expect(find.text('Rosa Quispe'), findsOneWidget);
    expect(find.byKey(const ValueKey('traspasar-mi-cupo')), findsNothing);
  });

  for (final estado in [
    'FINALIZADO',
    'CANCELADO',
    'DISUELTO_ANTICIPADAMENTE',
  ]) {
    testWidgets('grupo $estado: la puerta no aparece aunque el cupo sea mío', (
      tester,
    ) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/grupos/$_grupo/detalle',
        (s) => s.reply(
          200,
          _detalle([
            _integrante(1, _otroCupo, 'FIRMADO'),
            _integrante(2, _miCupo, 'FIRMADO', yo: true),
          ], estado: estado),
        ),
      );
      await _montar(tester, dio);
      expect(find.text('Rosa Quispe'), findsOneWidget);
      expect(find.byKey(const ValueKey('traspasar-mi-cupo')), findsNothing);
    });
  }

  for (final estado in ['EN_CURSO', 'SUSPENDIDO']) {
    testWidgets('grupo $estado con mi cupo firmado: la puerta sí aparece', (
      tester,
    ) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/grupos/$_grupo/detalle',
        (s) => s.reply(
          200,
          _detalle([
            _integrante(1, _otroCupo, 'FIRMADO'),
            _integrante(2, _miCupo, 'FIRMADO', yo: true),
          ], estado: estado),
        ),
      );
      await _montar(tester, dio);
      expect(find.byKey(const ValueKey('traspasar-mi-cupo')), findsOneWidget);
    });
  }
}
