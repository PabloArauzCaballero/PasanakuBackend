import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_retiro.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

const _grupo = 'c6900000-0000-4000-8000-000000000001';
const _otroGrupo = 'c6900000-0000-4000-8000-000000000002';
const _yo = 'c6900000-0000-4000-8000-000000000101';
const _cuota = 'c6900000-0000-4000-8000-000000000201';
const _rutaDeCuotas = '/aportes/participantes/$_yo/obligaciones-abiertas';

Map<String, Object?> _obligacion({
  required String estado,
  String monto = '100.00',
  String vence = '2026-12-01',
  String id = _cuota,
}) => {
  'obligacionId': id,
  'grupoId': _grupo,
  'periodoId': 'c6900000-0000-4000-8000-000000000301',
  'tipo': 'APORTE_PERIODICO',
  'pendiente': {'monto': monto, 'moneda': 'BOB'},
  'estado': estado,
  'vence': vence,
};

Map<String, Object?> _rechazo(String codigo, [Object? detalle]) => {
  'codigo': codigo,
  'mensaje': 'texto del servidor que no se muestra',
  'trazaId': 't-1',
  'detalle': ?detalle,
};

final _debe = (
  422,
  _rechazo('AP-CU65-06', {'monto': '150.50', 'moneda': 'BOB'}),
);

/// Lo que pasa cuando alguien pide salir de un grupo y todavía no puede. El backend es un doble
/// que contesta con la forma del contrato.
void main() {
  late DioAdapter adaptador;
  final visitadas = <String>[];

  Future<void> abrir(
    WidgetTester t, {
    List<Map<String, Object?>> cuotas = const [],
    (int, Map<String, Object?>)? previa,
  }) async {
    t.view.physicalSize = const Size(412, 915);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    visitadas.clear();
    final doble = dioSimulado();
    adaptador = doble.adaptador
      ..onGet(_rutaDeCuotas, (s) => s.reply(200, {'items': cuotas}));
    for (final g in [_grupo, _otroGrupo]) {
      adaptador.onGet(
        '/grupos/$g/retiros/previa',
        (s) => previa == null
            ? s.reply(200, {
                'posicion': 'ACREEDORA',
                'momento': 'AL_CIERRE',
                'montoADevolver': {'monto': '200.00', 'moneda': 'BOB'},
                'desde': '2027-02-01',
              })
            : s.reply(previa.$1, previa.$2),
      );
    }
    final enrutador = GoRouter(
      initialLocation: '/retiro/$_grupo',
      routes: [
        GoRoute(
          path: '/retiro/:g',
          builder: (_, e) => PantallaRetiro(
            grupoId: e.pathParameters['g']!,
            participanteId: _yo,
          ),
        ),
        GoRoute(path: '/', builder: (_, _) => const SizedBox()),
        GoRoute(
          path: '/:resto(.*)',
          builder: (_, e) {
            visitadas.add(e.uri.toString());
            return const SizedBox();
          },
        ),
      ],
    );
    addTearDown(enrutador.dispose);
    await t.pumpWidget(
      ProviderScope(
        retry: (_, _) => null,
        overrides: [
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(doble.dio),
        ],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: enrutador,
        ),
      ),
    );
    await t.pumpAndSettle();
  }

  void alPedirlo(int estado, Map<String, Object?> cuerpo) => adaptador.onPost(
    '/grupos/$_grupo/retiros',
    (s) => s.reply(estado, cuerpo),
    data: Matchers.any,
  );

  Future<void> pedir(WidgetTester t) async {
    await t.enterText(find.byType(TextField).first, 'Me mudo de ciudad');
    await t.pump();
    await t.tap(find.text('Solicitar el retiro'));
    await t.pumpAndSettle();
    await t.tap(find.text('Sí, pedir el retiro'));
    await t.pumpAndSettle();
  }

  testWidgets('ve cuánto se le devolvería y desde cuándo antes de confirmar', (
    t,
  ) async {
    await abrir(t);
    expect(find.text('Hasta Bs 200,00'), findsOneWidget);
    expect(find.textContaining('previsto para el 1 feb 2027'), findsOneWidget);
    await t.enterText(find.byType(TextField).first, 'Me mudo de ciudad');
    await t.pump();
    await t.tap(find.text('Solicitar el retiro'));
    await t.pumpAndSettle();
    // La hoja repite la misma cuenta.
    expect(find.text('Hasta Bs 200,00'), findsNWidgets(2));
    expect(find.textContaining('No se puede deshacer'), findsOneWidget);
  });

  testWidgets(
    'inválido: si no se pudo calcular cómo quedaría, no se puede pedir a ciegas',
    (t) async {
      await abrir(t, previa: (503, _rechazo('AP-CU65-07')));
      await t.enterText(find.byType(TextField).first, 'Me mudo de ciudad');
      await t.pump();
      await t.tap(find.text('Solicitar el retiro'), warnIfMissed: false);
      await t.pumpAndSettle();
      expect(find.text('¿Pedir tu retiro?'), findsNothing);
      expect(find.text('No pudimos calcular cómo quedarías'), findsOneWidget);
      expect(find.text('Volver a intentar'), findsOneWidget);
    },
  );

  testWidgets(
    'con una cuota vencida lo dice antes de llenar el formulario, con el importe del servidor',
    (t) async {
      await abrir(
        t,
        cuotas: [_obligacion(estado: 'EN_MORA')],
        previa: _debe,
      );
      expect(find.text('Primero pagá tu cuota vencida'), findsOneWidget);
      expect(find.textContaining('150,50'), findsOneWidget);
      expect(find.byType(TextField), findsNothing);
      expect(find.textContaining('seguís en el grupo'), findsOneWidget);
    },
  );

  testWidgets(
    'límite: en su plazo de gracia lo dice el servidor, con su importe, y el botón no promete una fecha que ya pasó',
    (t) async {
      await abrir(t, cuotas: [_obligacion(estado: 'PENDIENTE')]);
      expect(find.byType(TextField), findsOneWidget);
      alPedirlo(
        422,
        _rechazo('AP-CU65-06', {'monto': '100.00', 'moneda': 'BOB'}),
      );
      await pedir(t);
      expect(find.text('Primero pagá tu cuota vencida'), findsOneWidget);
      expect(find.textContaining('Debés Bs 100,00'), findsOneWidget);
      expect(find.textContaining('venció el 1 dic 2026'), findsOneWidget);
      expect(find.textContaining('Si no la pagás'), findsNothing);
      expect(find.textContaining('texto del servidor'), findsNothing);

      await t.tap(find.byKey(const ValueKey('aportar-cuota')));
      await t.pumpAndSettle();
      expect(visitadas, ['/pasanaku/obligaciones/$_cuota/aportar']);
    },
  );

  testWidgets(
    'hablar con soporte abre el ticket con el grupo, sin el importe en la URL',
    (t) async {
      await abrir(
        t,
        cuotas: [_obligacion(estado: 'EN_MORA')],
        previa: _debe,
      );
      await t.tap(find.text('Hablar con soporte'));
      await t.pumpAndSettle();
      expect(visitadas, [
        '/soporte/tickets/nuevo?referenciaTipo=GRUPO&referenciaId=$_grupo',
      ]);
    },
  );

  testWidgets(
    'después de pagarla vuelve al formulario con el motivo escrito y puede irse',
    (t) async {
      await abrir(t, cuotas: [_obligacion(estado: 'PENDIENTE')]);
      alPedirlo(
        422,
        _rechazo('AP-CU65-06', {'monto': '100.00', 'moneda': 'BOB'}),
      );
      await pedir(t);
      adaptador.onGet(
        _rutaDeCuotas,
        (s) => s.reply(200, {'items': <Object>[]}),
      );
      await t.tap(find.text('Ya la pagué, volver a pedirlo'));
      await t.pumpAndSettle();
      expect(find.text('Me mudo de ciudad'), findsOneWidget);
      alPedirlo(201, {
        'solicitudId': 'c6900000-0000-4000-8000-000000000401',
        'posicion': 'ACREEDORA',
      });
      await pedir(t);
      expect(find.text('A tu favor'), findsOneWidget);
      await t.tap(find.text('Ver lo que te toca'));
      await t.pumpAndSettle();
      expect(visitadas, ['/pasanaku/repartos']);
    },
  );

  testWidgets(
    'si la cuenta cambió, no se va: la ve de nuevo y confirma la de ahora',
    (t) async {
      await abrir(t);
      alPedirlo(422, _rechazo('AP-CU65-08'));
      adaptador.onGet(
        '/grupos/$_grupo/retiros/previa',
        (s) => s.reply(200, {
          'posicion': 'ACREEDORA',
          'momento': 'AL_CIERRE',
          'montoADevolver': {'monto': '150.00', 'moneda': 'BOB'},
        }),
      );
      expect(find.text('Hasta Bs 200,00'), findsOneWidget);
      await pedir(t);
      expect(find.text('No pedimos tu retiro'), findsOneWidget);
      expect(find.text('Hasta Bs 200,00'), findsNothing);
      expect(find.text('Hasta Bs 150,00'), findsOneWidget);
      expect(find.text('Me mudo de ciudad'), findsOneWidget);
      // Lo que se manda es lo que vio.
      Object? cuerpo;
      adaptador.onPost(
        '/grupos/$_grupo/retiros',
        (s) => s.replyCallback(201, (pedido) {
          cuerpo = pedido.data;
          return {
            'solicitudId': 'c6900000-0000-4000-8000-000000000401',
            'posicion': 'ACREEDORA',
          };
        }),
        data: Matchers.any,
      );
      await pedir(t);
      expect('$cuerpo', contains('150.00'));
      expect(find.text('A tu favor'), findsOneWidget);
    },
  );

  // El servidor llama ACREEDORA también a quien se va de un grupo que no arrancó sin haber aportado nada.
  for (final (caso, previa, antes, despues, sigue) in [
    (
      'sin haber aportado, queda en cero y no hay nada que seguir',
      {'posicion': 'ACREEDORA', 'momento': 'AL_INSTANTE'},
      'No debés nada y no queda nada por devolverte.',
      'En cero',
      false,
    ),
    (
      'si el grupo no arrancó, se le devuelve completo y no «al cierre»',
      {
        'posicion': 'ACREEDORA',
        'momento': 'AL_INSTANTE',
        'montoADevolver': {'monto': '500.00', 'moneda': 'BOB'},
      },
      'se te devuelve completo',
      'Bs 500,00. Es lo que aportaste. El grupo todavía no arrancó, así que se te devuelve completo.',
      true,
    ),
    (
      'con el grupo en marcha, la misma cuenta y la misma previsión',
      {
        'posicion': 'ACREEDORA',
        'momento': 'AL_CIERRE',
        'montoADevolver': {'monto': '200.00', 'moneda': 'BOB'},
        'desde': '2027-02-01',
      },
      'previsto para el 1 feb 2027',
      'Hasta Bs 200,00. Es lo que aportaste. Se te devuelve a tu saldo cuando el grupo termine, previsto para el 1 feb 2027',
      true,
    ),
  ]) {
    testWidgets('lo que lee después de retirarse es lo que vio antes: $caso', (
      t,
    ) async {
      await abrir(t, previa: (200, previa));
      expect(find.textContaining(antes), findsOneWidget);
      alPedirlo(201, {
        'solicitudId': 'c6900000-0000-4000-8000-000000000401',
        'posicion': 'ACREEDORA',
      });
      await pedir(t);
      expect(find.textContaining(despues), findsOneWidget);
      expect(
        find.text('Ver lo que te toca'),
        sigue ? findsOneWidget : findsNothing,
      );
      expect(find.textContaining('al cierre del ciclo'), findsNothing);
    });
  }

  testWidgets('quien ya cobró ve cuánto le falta aportar', (t) async {
    await abrir(t);
    alPedirlo(
      422,
      _rechazo('AP-CU65-02', {'monto': '300.00', 'moneda': 'BOB'}),
    );
    await pedir(t);
    expect(find.text('Todavía no podés salir del grupo'), findsOneWidget);
    expect(find.textContaining('Bs 300,00'), findsOneWidget);
    expect(find.text('Hablar con soporte'), findsOneWidget);
    // No se habló de una cuota: el botón tampoco.
    expect(find.text('Ya lo completé, volver a pedirlo'), findsOneWidget);
    expect(find.text('Ya la pagué, volver a pedirlo'), findsNothing);
  });

  testWidgets(
    'inválido: si no se pudieron revisar las cuotas, no se pidió nada',
    (t) async {
      await abrir(t);
      alPedirlo(503, _rechazo('AP-CU65-07'));
      await pedir(t);
      expect(find.textContaining('no pedimos tu retiro'), findsOneWidget);
      expect(find.text('Volver a intentar'), findsOneWidget);
      expect(find.text('Primero pagá tu cuota vencida'), findsNothing);
    },
  );

  testWidgets('el rechazo de un grupo no aparece al abrir el retiro de otro', (
    t,
  ) async {
    await abrir(t);
    alPedirlo(422, _rechazo('AP-CU65-06', {'monto': '9.00', 'moneda': 'BOB'}));
    await pedir(t);
    final contexto = t.element(find.byType(PantallaRetiro));
    contexto.go('/');
    await t.pumpAndSettle();
    t.element(find.byType(SizedBox).first).go('/retiro/$_otroGrupo');
    await t.pumpAndSettle();
    expect(find.text('Primero pagá tu cuota vencida'), findsNothing);
    expect(find.byType(TextField), findsOneWidget);
  });
}
