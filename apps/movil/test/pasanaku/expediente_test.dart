import 'dart:convert';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/expediente/acceso_a_los_expedientes.dart';
import 'package:aportaya_movil/pantallas/pasanaku/expediente/dominio/mi_expediente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/expediente/rutas_del_expediente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/expediente/textos_del_expediente.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../alianzas/doble_de_la_tienda.dart' show rechazo, responderSegun;
import '../comun.dart';
import 'expediente_de_ejemplo.dart';

/// Condición 66 · ver el caso, contar qué pasó y pedir otra revisión. DOBLE del contrato de garantia
/// 5.1; los datos son SINTÉTICOS.
void main() {
  late Dio dio;
  late List<RequestOptions> envios;
  late List<Map<String, dynamic>> casos;

  const ruta = '/incumplimientos/mios/$idDelCaso';

  setUp(() {
    dio = dioSimulado().dio;
    envios = [];
    casos = [expediente()];
    responderSegun(
      dio,
      '/incumplimientos/mios',
      (_) => (
        200,
        {'items': casos, 'pagina': 1, 'limite': 50, 'total': casos.length},
      ),
    );
    responderSegun(dio, ruta, (_) => (200, casos.first));
  });

  void contestar(
    String escrito,
    (int, Object?) Function(RequestOptions o) respuesta,
  ) => responderSegun(
    dio,
    '/incumplimientos/$idDelCaso/$escrito',
    metodo: 'POST',
    (o) {
      envios.add(o);
      return respuesta(o);
    },
  );

  Future<GoRouter> montar(
    WidgetTester t, {
    String? inicial,
    double letra = 1,
    Size tamano = const Size(412, 1800),
  }) async {
    final sesion = await sesionActivaDePrueba();
    addTearDown(sesion.dispose);
    t.view.physicalSize = tamano;
    t.view.devicePixelRatio = 1;
    t.platformDispatcher.textScaleFactorTestValue = letra;
    addTearDown(t.view.reset);
    addTearDown(t.platformDispatcher.clearAllTestValues);
    final rutas = GoRouter(
      initialLocation: inicial ?? rutaDelExpediente(idDelCaso),
      routes: [
        ...rutasDelExpediente,
        GoRoute(
          path: '/estado',
          builder: (_, _) => const Scaffold(body: AccesoALosExpedientes()),
        ),
        GoRoute(
          path: '/grupos',
          builder: (_, _) =>
              const Scaffold(body: AccesoALosExpedientes(aunSinLeer: false)),
        ),
        GoRoute(
          path: '/pasanaku/obligaciones/:id/aportar',
          builder: (_, s) =>
              Scaffold(body: Text('pagar ${s.pathParameters['id']}')),
        ),
        GoRoute(
          path: '/soporte/ayuda',
          builder: (_, _) => const Scaffold(body: Text('soporte')),
        ),
      ],
    );
    addTearDown(rutas.dispose);
    await t.pumpWidget(
      ProviderScope(
        retry: (_, _) => null,
        overrides: [
          dioProvider.overrideWithValue(dio),
          sesionProvider.overrideWithValue(sesion),
          relojDeSesionProvider.overrideWithValue(
            () => DateTime.utc(2026, 12, 25, 12),
          ),
        ],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: rutas,
        ),
      ),
    );
    await asentar(t);
    return rutas;
  }

  Finder llave(String k) => find.byKey(ValueKey(k));

  Future<void> escribir(WidgetTester t, String campo, String texto) =>
      t.enterText(
        find.descendant(of: llave(campo), matching: find.byType(EditableText)),
        texto,
      );

  Future<void> enviar(WidgetTester t) async {
    await t.ensureVisible(llave('caso-enviar'));
    await t.tap(llave('caso-enviar'));
    await asentar(t);
  }

  group('ver', () {
    testWidgets('correcto: motivo, monto, fecha límite con hora y qué hacer', (
      t,
    ) async {
      final asa = t.ensureSemantics();
      await montar(t);
      expect(find.text('Una cuota figura sin pagar'), findsOneWidget);
      expect(find.textContaining('200,00'), findsWidgets);
      expect(
        find.textContaining('4 ene 2027, 23:59 (La\u00a0Paz)'),
        findsOneWidget,
      );
      expect(find.text('Faltan 10 días'), findsOneWidget);
      expect(find.text('Cuota del periodo 3 sin registrar'), findsOneWidget);
      expect(find.text('Caso EXP-SINT-0001'), findsOneWidget);
      expect(llave('caso-responder'), findsOneWidget);
      await expectLater(t, meetsGuideline(androidTapTargetGuideline));
      await expectLater(t, meetsGuideline(textContrastGuideline));
      asa.dispose();
    });

    for (final (situacion, estado, puedeEscribir) in [
      ('EN_PLAZO_DE_DESCARGO', 'Podés responder', true),
      ('DESCARGO_SIN_RESOLVER', 'Lo estamos revisando', false),
      ('EN_PLAZO_DE_APELACION', 'Podés pedir otra revisión', true),
      ('EN_APELACION', 'En segunda revisión', false),
      ('TERMINADO', 'Cerrado', false),
      ('FIRME', 'Terminó el plazo', false),
      ('ALGO_NUEVO', 'En curso', false),
    ]) {
      testWidgets('límite: $situacion', (t) async {
        casos = [expediente(situacion: situacion)];
        await montar(t);
        expect(find.text(estado), findsOneWidget);
        expect(
          llave('caso-responder'),
          puedeEscribir ? findsOneWidget : findsNothing,
        );
        expect(
          llave('caso-soporte'),
          situacion == 'FIRME' ? findsOneWidget : findsNothing,
        );
      });
    }

    testWidgets('correcto: la respuesta y lo que se había escrito', (t) async {
      casos = [
        expediente(situacion: 'EN_PLAZO_DE_APELACION', descargo: rechazado()),
      ];
      await montar(t);
      expect(find.text('Pagué el lunes por transferencia'), findsOneWidget);
      expect(find.text('No figura el pago en el extracto'), findsOneWidget);
    });

    for (final situacion in ['EN_PLAZO_DE_DESCARGO', 'EN_PLAZO_DE_APELACION']) {
      testWidgets('límite: $situacion sin fecha todavía, igual se escribe', (
        t,
      ) async {
        casos = [expediente(situacion: situacion, hasta: null)];
        await montar(t);
        expect(llave('caso-sin-fecha'), findsOneWidget);
        expect(find.textContaining('Paz'), findsNothing);
        expect(llave('caso-responder'), findsOneWidget);
      });
    }

    testWidgets('límite: firme tras apelar no dice que venció un plazo', (
      t,
    ) async {
      casos = [
        expediente(
          situacion: 'FIRME',
          descargo: rechazado(),
          apelacion: {
            'argumento': 'Falta mirar el comprobante',
            'estado': 'RECHAZADA',
            'presentadaEn': '2026-12-31T14:00:00Z',
            'resolverAntesDe': '2027-01-05T14:00:00Z',
            'resolucion': 'El comprobante es de otra cuota',
            'resueltaEn': '2027-01-04T14:00:00Z',
          },
        ),
      ];
      await montar(t);
      expect(find.text('Terminó la revisión'), findsOneWidget);
      expect(find.text('Terminó el plazo'), findsNothing);
      expect(find.text('El comprobante es de otra cuota'), findsOneWidget);
    });

    testWidgets('inválido: refrescar la lista sin servicio no rompe nada', (
      t,
    ) async {
      await montar(t, inicial: rutaDeMisExpedientes);
      responderSegun(
        dio,
        '/incumplimientos/mios',
        (_) => (503, rechazo('AP-INT-03')),
      );
      await t.fling(find.byType(Scrollable).first, const Offset(0, 500), 1500);
      await asentar(t);
      await t.pump(const Duration(seconds: 2));
      expect(t.takeException(), isNull);
    });

    testWidgets('inválido: un caso ilegible no tapa a los demás', (t) async {
      casos = [
        {...expediente(id: otroCaso), 'montoInvolucrado': null},
        expediente(),
      ];
      await montar(t, inicial: rutaDeMisExpedientes);
      expect(llave('expediente-$idDelCaso'), findsOneWidget);
      expect(llave('expediente-$otroCaso'), findsNothing);
    });

    testWidgets('inválido: si no se entiende ninguno, no dice que no hay', (
      t,
    ) async {
      casos = [
        {...expediente(), 'montoInvolucrado': null},
      ];
      await montar(t, inicial: rutaDeMisExpedientes);
      expect(find.text(TextosDelExpediente.vacioTitulo), findsNothing);
      expect(find.text('Volver a intentar'), findsOneWidget);
    });

    testWidgets('límite: la lista vacía orienta', (t) async {
      casos = [];
      await montar(t, inicial: rutaDeMisExpedientes);
      expect(find.text(TextosDelExpediente.vacioTitulo), findsOneWidget);
    });

    testWidgets('correcto: de la lista se entra al caso, y se paga la cuota', (
      t,
    ) async {
      await montar(t, inicial: rutaDeMisExpedientes);
      await t.tap(llave('expediente-$idDelCaso'));
      await asentar(t);
      await t.ensureVisible(llave('caso-pagar'));
      await t.tap(llave('caso-pagar'));
      await asentar(t);
      expect(find.text('pagar $idDeLaCuota'), findsOneWidget);
    });

    testWidgets('inválido: el caso de otra persona es 404 y no muestra nada', (
      t,
    ) async {
      responderSegun(dio, ruta, (_) => (404, rechazo('AP-CU25-02')));
      await montar(t);
      expect(find.text(TextosDelExpediente.noEsta), findsOneWidget);
      expect(find.textContaining('200,00'), findsNothing);
    });

    testWidgets('inválido: con el servicio caído se puede reintentar', (
      t,
    ) async {
      var cae = true;
      responderSegun(
        dio,
        ruta,
        (_) => cae ? (503, rechazo('AP-INT-03')) : (200, casos.first),
      );
      await montar(t);
      expect(llave('caso-responder'), findsNothing);
      cae = false;
      await t.tap(find.text('Volver a intentar'));
      await asentar(t);
      expect(llave('caso-responder'), findsOneWidget);
    });

    for (final inicial in [
      rutaDeMisExpedientes,
      rutaDelExpediente(idDelCaso),
      '${rutaDelExpediente(idDelCaso)}/descargo',
    ]) {
      testWidgets('límite: 320 px con letra al doble, $inicial', (t) async {
        casos = [
          expediente(situacion: 'EN_PLAZO_DE_APELACION', descargo: rechazado()),
        ];
        await montar(
          t,
          inicial: inicial,
          letra: 2,
          tamano: const Size(320, 700),
        );
        expect(t.takeException(), isNull);
      });
    }
  });

  group('acceso desde «mi estado»', () {
    testWidgets('correcto: el que vence primero, con su fecha', (t) async {
      casos = [
        expediente(id: otroCaso, hasta: '2027-01-12T03:59:59Z'),
        expediente(),
      ];
      await montar(t, inicial: '/estado');
      expect(find.textContaining('4 ene 2027, 23:59'), findsOneWidget);
      await t.tap(llave('acceso-expedientes'));
      await asentar(t);
      expect(llave('caso-responder'), findsOneWidget);
    });

    testWidgets('límite: el que no tiene fecha va último', (t) async {
      casos = [expediente(id: otroCaso, hasta: null), expediente()];
      await montar(t, inicial: '/estado');
      expect(find.textContaining('4 ene 2027, 23:59'), findsOneWidget);
    });

    testWidgets('límite: sin fecha todavía no la inventa', (t) async {
      casos = [expediente(hasta: null)];
      await montar(t, inicial: '/estado');
      expect(llave('acceso-expediente-urgente'), findsOneWidget);
      expect(find.textContaining('Tenés tiempo'), findsNothing);
    });

    testWidgets('límite: sin casos no ocupa nada', (t) async {
      casos = [];
      await montar(t, inicial: '/estado');
      expect(llave('acceso-expedientes'), findsNothing);
    });

    testWidgets('límite: un servidor sin la operación no ofrece el enlace', (
      t,
    ) async {
      responderSegun(
        dio,
        '/incumplimientos/mios',
        (_) => (403, rechazo('AP-SEG-01')),
      );
      await montar(t, inicial: '/estado');
      expect(llave('acceso-expedientes'), findsNothing);
    });

    testWidgets('límite: en «Tus grupos» se ve el pendiente, y un corte no', (
      t,
    ) async {
      await montar(t, inicial: '/grupos');
      expect(llave('acceso-expediente-urgente'), findsOneWidget);
    });

    testWidgets('inválido: en «Tus grupos», un corte no agrega ruido', (
      t,
    ) async {
      responderSegun(
        dio,
        '/incumplimientos/mios',
        (_) => (503, rechazo('AP-INT-03')),
      );
      await montar(t, inicial: '/grupos');
      expect(llave('acceso-expedientes'), findsNothing);
    });

    testWidgets('inválido: si no se pudieron traer, el camino sigue', (
      t,
    ) async {
      responderSegun(
        dio,
        '/incumplimientos/mios',
        (_) => (503, rechazo('AP-INT-03')),
      );
      await montar(t, inicial: '/estado');
      expect(llave('acceso-expedientes'), findsOneWidget);
    });
  });

  group('responder', () {
    Future<GoRouter> abrir(WidgetTester t) async {
      final rutas = await montar(t);
      await t.ensureVisible(llave('caso-responder'));
      await t.tap(llave('caso-responder'));
      await asentar(t);
      return rutas;
    }

    testWidgets('correcto: manda el texto y el comprobante, una sola vez', (
      t,
    ) async {
      contestar('descargo', (_) {
        casos = [expediente(situacion: 'DESCARGO_SIN_RESOLVER')];
        return (201, {'descargoId': otroCaso, 'estado': 'PRESENTADO'});
      });
      await abrir(t);
      expect(find.textContaining('4 ene 2027, 23:59'), findsOneWidget);
      await escribir(t, 'caso-texto', '  Pagué el lunes  ');
      await escribir(t, 'caso-comprobante', '123456');
      await t.ensureVisible(llave('caso-enviar'));
      await t.tap(llave('caso-enviar'));
      await t.tap(llave('caso-enviar'), warnIfMissed: false);
      await asentar(t);
      final cuerpo = envios.single.data as Map<String, dynamic>;
      expect(cuerpo['argumento'], 'Pagué el lunes');
      expect(jsonDecode(cuerpo['evidenciasJson'] as String), [
        {'tipo': 'NUMERO_DE_COMPROBANTE', 'valor': '123456'},
      ]);
      expect(find.text('Lo estamos revisando'), findsOneWidget);
    });

    testWidgets('límite: sin comprobante va una lista vacía', (t) async {
      contestar('descargo', (_) => (201, <String, dynamic>{}));
      await abrir(t);
      await escribir(t, 'caso-texto', 'No me funcionó el QR');
      await enviar(t);
      expect(
        (envios.single.data as Map<String, dynamic>)['evidenciasJson'],
        '[]',
      );
    });

    testWidgets('inválido: vacío no se manda y lo dice en el campo', (t) async {
      contestar('descargo', (_) => (201, <String, dynamic>{}));
      await abrir(t);
      await escribir(t, 'caso-texto', '   ');
      await enviar(t);
      expect(envios, isEmpty);
      expect(find.text(TextosDelExpediente.vacioElCampo), findsOneWidget);
    });

    testWidgets('inválido: un corte conserva lo escrito, también al salir', (
      t,
    ) async {
      var cae = true;
      contestar(
        'descargo',
        (_) => cae ? (503, rechazo('AP-INT-03')) : (201, <String, dynamic>{}),
      );
      final rutas = await abrir(t);
      await escribir(t, 'caso-texto', 'Mi explicación larga');
      await enviar(t);
      expect(llave('caso-error'), findsOneWidget);
      expect(find.text('Mi explicación larga'), findsOneWidget);
      rutas.pop();
      await asentar(t);
      await t.ensureVisible(llave('caso-responder'));
      await t.tap(llave('caso-responder'));
      await asentar(t);
      expect(find.text('Mi explicación larga'), findsOneWidget);
      cae = false;
      await enviar(t);
      expect(
        (envios.last.data as Map<String, dynamic>)['argumento'],
        'Mi explicación larga',
      );
    });

    testWidgets('inválido: el plazo venció mientras escribía', (t) async {
      contestar('descargo', (_) {
        casos = [expediente(situacion: 'FIRME')];
        return (422, rechazo('AP-CU25-02'));
      });
      final rutas = await abrir(t);
      await escribir(t, 'caso-texto', 'Llegué tarde');
      await enviar(t);
      expect(find.textContaining('El plazo ya terminó'), findsOneWidget);
      rutas.pop();
      await asentar(t);
      expect(find.text('Terminó el plazo'), findsOneWidget);
    });

    testWidgets('inválido: un comprobante ilegible dice cómo seguir', (
      t,
    ) async {
      contestar('descargo', (_) => (422, rechazo('AP-CU25-13')));
      await abrir(t);
      await escribir(t, 'caso-texto', 'Pagué');
      await enviar(t);
      expect(
        find.textContaining('número de comprobante. Revisalo'),
        findsOneWidget,
      );
      expect(find.text('Pagué'), findsOneWidget);
    });

    // R2: se perdió la respuesta del primer envío, la persona corrige y vuelve a mandar.
    for (final (tipo, situacion, ruta) in [
      ('descargo', 'EN_PLAZO_DE_DESCARGO', 'descargo'),
      ('apelación', 'EN_PLAZO_DE_APELACION', 'descargo/apelacion'),
    ]) {
      for (final corrige in [true, false]) {
        testWidgets(
          'inválido: $tipo reenviado tras un corte, ${corrige ? 'corregido: no se da por recibido' : 'igual: recibido'}',
          (t) async {
            casos = [
              expediente(
                situacion: situacion,
                descargo: situacion == 'EN_PLAZO_DE_APELACION'
                    ? rechazado()
                    : null,
              ),
            ];
            contestar(ruta, (o) {
              final escrito = {
                'argumento': 'Pagué',
                'estado': 'PRESENTADO',
                'evidenciasJson': '[]',
                'presentadoEn': '2026-12-25T12:00:00Z',
                'presentadaEn': '2026-12-25T12:00:00Z',
              };
              final esElPrimero = envios.length == 1;
              casos = [
                tipo == 'descargo'
                    ? expediente(
                        situacion: 'DESCARGO_SIN_RESOLVER',
                        descargo: escrito,
                      )
                    : expediente(
                        situacion: 'EN_APELACION',
                        descargo: rechazado(),
                        apelacion: escrito,
                      ),
              ];
              return esElPrimero
                  ? (503, rechazo('AP-INT-03'))
                  : (200, {'esNuevo': false, 'esNueva': false});
            });
            await abrir(t);
            await escribir(t, 'caso-texto', 'Pagué');
            await enviar(t);
            expect(llave('caso-error'), findsOneWidget);
            if (corrige) {
              await escribir(t, 'caso-texto', 'Pagué el lunes');
            }
            await enviar(t);
            expect(envios, hasLength(2));
            if (!corrige) {
              expect(llave('caso-vale-el-anterior'), findsNothing);
              expect(find.text('Pagué'), findsOneWidget);
              return;
            }
            expect(llave('caso-vale-el-anterior'), findsOneWidget);
            expect(find.text('Pagué el lunes'), findsOneWidget);
            expect(find.text(TextosDelExpediente.enviado), findsNothing);
            await enviar(t); // ahora lleva al caso: no manda de nuevo
            expect(envios, hasLength(2));
            expect(find.text('Pagué'), findsOneWidget);
          },
        );
      }
    }

    testWidgets('límite: el tope cuenta como el servidor, también con emojis', (
      t,
    ) async {
      contestar('descargo', (_) => (201, <String, dynamic>{}));
      await abrir(t);
      await escribir(t, 'caso-texto', '😀' * 2100);
      await t.pump();
      expect(find.text('2000 de 2000'), findsOneWidget);
      await enviar(t);
      final mandado =
          (envios.single.data as Map<String, dynamic>)['argumento'] as String;
      expect(mandado.length, 2000);
      expect(mandado, '😀' * 1000);
    });

    testWidgets('correcto: pedir otra revisión va a la apelación', (t) async {
      casos = [
        expediente(situacion: 'EN_PLAZO_DE_APELACION', descargo: rechazado()),
      ];
      contestar('descargo/apelacion', (_) => (201, <String, dynamic>{}));
      await abrir(t);
      expect(llave('caso-comprobante'), findsNothing);
      await escribir(t, 'caso-texto', 'Falta mirar el comprobante');
      await enviar(t);
      expect(envios.single.data, {'argumento': 'Falta mirar el comprobante'});
    });
  });

  test('límite: lo que no se conoce no rompe la lectura', () {
    final e = MiExpediente.desde({
      ...expediente(situacion: 'OTRA'),
      'tipo': 'NUEVO',
      'campoNuevo': 1,
    });
    expect(e.situacion, SituacionDelCaso.desconocida);
    expect(e.limite, isNull);
    expect(TextosDelExpediente.motivo(e.tipo), contains('por aclarar'));
  });
}
