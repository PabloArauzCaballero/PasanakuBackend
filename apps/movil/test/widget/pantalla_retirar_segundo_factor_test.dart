import 'dart:convert';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import '../comun_retiro.dart';

const _cuenta = '11111111-1111-4111-8111-111111111111';
const _destino = '22222222-2222-4222-8222-222222222222';
const _evidencia =
    'eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1In0.firma-de-prueba-del-doble';

/// dec11 lote8 · el segundo factor del retiro, por la pantalla: desafío ligado → código → verificación → evidencia →
/// retiro. El transporte es un doble (`http_mock_adapter`); los cuerpos y cabeceras que la app manda se capturan y se
/// comparan con el pacto `nucleo-financiero-identidad-step-up-ligado-al-retiro.json` en `contrato_del_retiro_test`.
void main() {
  late DateTime ahora;

  setUp(() => ahora = DateTime.utc(2026, 12, 10, 12));

  /// Lo que la app pidió, en orden, para poder afirmar qué viajó y qué no.
  late List<({String ruta, Map<String, dynamic> cuerpo, String? clave})>
  pedidos;

  /// Todo lo que viajó, en orden.
  late List<String> viajes;

  Future<void> montar(
    WidgetTester tester, {
    String? tipoDeFactor = 'TOTP',
    int minutosDeVida = 5,
    (int, String)? desafioRechazado,
    Map<String, String>? detalleDelRechazo,
    Map<String, int> sinRed = const {},
    void Function(DioAdapter)? verificacion,
    void Function(DioAdapter)? retiro,
  }) async {
    tester.view.physicalSize = const Size(412, 2000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    pedidos = [];
    viajes = [];
    final (:dio, :adaptador) = dioSimulado();
    // La red se corta ANTES de que el doble responda: las primeras N veces que se pide esa ruta no llega nada. Va
    // primero en la cadena para que los interceptores reales de la app traduzcan el error como en producción.
    final cortes = Map<String, int>.of(sinRed);
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          final clave = cortes.keys
              .where((k) => o.path.contains(k) && cortes[k]! > 0)
              .firstOrNull;
          if (clave == null) return h.next(o);
          cortes[clave] = cortes[clave]! - 1;
          h.reject(
            DioException.connectionError(
              requestOptions: o,
              reason: 'sin red del doble',
            ),
            true,
          );
        },
      ),
    );
    // Primero de todos, para ver también los pedidos que la red se come.
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          viajes.add('${o.method} ${o.path}');
          if (o.method == 'POST') {
            final d = o.data;
            pedidos.add((
              ruta: o.path,
              cuerpo: d == null
                  ? <String, dynamic>{}
                  : Map<String, dynamic>.from(
                      (d is String ? jsonDecode(d) : d) as Map,
                    ),
              clave: o.headers['Idempotency-Key'] as String?,
            ));
          }
          h.next(o);
        },
      ),
    );
    var numero = 0;
    conRetiroDisponible(adaptador);
    adaptador.onPost('/sesiones/desafios', (s) {
      if (desafioRechazado != null) {
        return s.reply(desafioRechazado.$1, {
          'codigo': desafioRechazado.$2,
          'mensaje': 'rechazo del doble',
          'trazaId': 'traza-d',
          'detalle': ?detalleDelRechazo,
        });
      }
      return s.reply(201, {
        'desafioId': '3333333${numero++}-3333-4333-8333-333333333333',
        'expiraEn': ahora
            .add(Duration(minutes: minutosDeVida))
            .toIso8601String(),
        'tipoDeFactor': ?tipoDeFactor,
      });
    });
    if (verificacion != null) {
      verificacion(adaptador);
    } else {
      adaptador.onPost(
        RegExp(r'/sesiones/desafios/[^/]+/verificacion'),
        (s) => s.reply(200, {
          'evidencia': _evidencia,
          'expiraEn': ahora.add(const Duration(minutes: 5)).toIso8601String(),
          'jti': '44444444-4444-4444-8444-444444444444',
        }),
      );
    }
    if (retiro != null) {
      retiro(adaptador);
    } else {
      adaptador.onPost(
        '/billetera/retiros',
        (s) => s.reply(
          201,
          ejemplo('nucleo-financiero', 'solicitarRetiro', 'ok')['cuerpo'],
        ),
      );
    }
    await tester.pumpWidget(
      conApp(
        const PantallaRetirar(cuentaId: _cuenta),
        dio: dio,
        extra: [relojDeSesionProvider.overrideWithValue(() => ahora)],
      ),
    );
    await asentar(tester);
  }

  Future<void> pedirElCodigo(WidgetTester tester, {String monto = '50'}) async {
    await llegarAlCodigo(tester, monto: monto);
  }

  Future<void> escribirElCodigo(WidgetTester tester, String codigo) async {
    // El código se pega en la primera celda del campo OTP y se reparte entre las seis.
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

  List<Map<String, dynamic>> deRuta(String patron) => [
    for (final p in pedidos)
      if (RegExp(patron).hasMatch(p.ruta)) p.cuerpo,
  ];

  group('correcto', () {
    testWidgets(
      'abre el desafío ligado a ESTE retiro, pide el código DESPUÉS, verifica y manda la evidencia con la misma clave',
      (tester) async {
        await montar(tester);
        // Antes de confirmar no hay desafío ni campo de código en el formulario.
        expect(find.byType(CampoOTP), findsNothing);
        await pedirElCodigo(tester);

        final desafio = pedidos.singleWhere(
          (p) => p.ruta == '/sesiones/desafios',
        );
        expect(desafio.cuerpo['proposito'], 'RETIRO');
        final ligadura = desafio.cuerpo['ligadura'] as Map;
        expect(ligadura['cuentaBilleteraId'], _cuenta);
        expect(ligadura['instrumentoDestinoId'], _destino);
        expect(ligadura['monto'], '50.00');
        expect(ligadura['moneda'], 'BOB');
        expect(
          find.text(
            'Abrí tu app de autenticación y escribí el código de 6 números que muestra ahora.',
          ),
          findsOneWidget,
        );
        expect(find.text('El código vence en 5:00'), findsOneWidget);

        await escribirElCodigo(tester, '123456');

        final verificacion = deRuta(r'/verificacion');
        expect(verificacion, hasLength(1));
        expect((verificacion.single['factor'] as Map)['tipo'], 'TOTP');
        final retiros = pedidos.where((p) => p.ruta == '/billetera/retiros');
        expect(retiros, hasLength(1));
        final r = retiros.single;
        expect(r.cuerpo['evidenciaMfa'], _evidencia);
        expect(
          r.cuerpo.containsKey('factorMfa'),
          isFalse,
          reason: 'el código crudo no viaja',
        );
        expect((r.cuerpo['monto'] as Map)['monto'], '50.00');
        expect(r.clave, ligadura['claveIdempotencia']);
        // El costo se cotizó antes, con la MISMA clave, y el retiro lo cita (AP-CU11-10/12).
        final cotizar = pedidos.singleWhere(
          (p) => p.ruta == '/billetera/cotizaciones',
        );
        expect(cotizar.cuerpo['operacion'], 'RETIRO');
        expect(cotizar.clave, r.clave);
        expect(r.cuerpo['cotizacionId'], cotizacionDelRetiro);
        expect(find.text('Retiro solicitado'), findsOneWidget);
      },
    );

    testWidgets('un factor por mensaje dice «te mandamos» y ofrece reenviar', (
      tester,
    ) async {
      await montar(tester, tipoDeFactor: 'CORREO');
      await pedirElCodigo(tester);
      expect(
        find.text(
          'Te mandamos un código de 6 números. Escribilo para confirmar este retiro.',
        ),
        findsOneWidget,
      );
      expect(find.text('Podés pedir otro código en 60 s'), findsOneWidget);
      // Una app de autenticación no tiene nada que reenviar.
    });

    testWidgets('con TOTP no hay botón de reenvío', (tester) async {
      await montar(tester);
      await pedirElCodigo(tester);
      expect(find.textContaining('Podés pedir otro código'), findsNothing);
      expect(find.text('Reenviar código'), findsNothing);
    });
  });

  group('límite', () {
    testWidgets('el vencimiento se ve y, vencido, ya no se puede escribir', (
      tester,
    ) async {
      await montar(tester, minutosDeVida: 1);
      await pedirElCodigo(tester);
      expect(find.text('El código vence en 1:00'), findsOneWidget);
      ahora = ahora.add(const Duration(seconds: 61));
      await tester.pump(const Duration(seconds: 1));
      expect(
        find.text(
          'El código venció. Pedí uno nuevo para seguir con el retiro.',
        ),
        findsWidgets,
      );
      expect(
        find.widgetWithText(FilledButton, 'Pedir otro código'),
        findsOneWidget,
      );
      expect(deRuta(r'/verificacion'), isEmpty);
    });

    testWidgets(
      'el reenvío se habilita al minuto y abre OTRO desafío con otra clave',
      (tester) async {
        await montar(tester, tipoDeFactor: 'CORREO');
        await pedirElCodigo(tester);
        ahora = ahora.add(const Duration(seconds: 61));
        await tester.pump(const Duration(seconds: 1));
        await tester.tap(find.text('Reenviar código'));
        await asentar(tester);
        final desafios = pedidos
            .where((p) => p.ruta == '/sesiones/desafios')
            .toList();
        expect(desafios, hasLength(2));
        expect(desafios[0].clave, isNot(desafios[1].clave));
      },
    );

    testWidgets('doble toque en confirmar: un solo desafío', (tester) async {
      await montar(tester);
      await teclearMonto(tester, '50');
      await tester.pump();
      await tester.tap(find.widgetWithText(FilledButton, 'Ver cuánto recibís'));
      await asentar(tester);
      final boton = find.widgetWithText(
        FilledButton,
        'Confirmar con tu segundo factor',
      );
      await tester.tap(boton);
      await tester.tap(boton, warnIfMissed: false);
      await asentar(tester);
      expect(
        pedidos.where((p) => p.ruta == '/sesiones/desafios'),
        hasLength(1),
      );
    });

    testWidgets('si la persona cambia el monto, el desafío abierto se descarta', (
      tester,
    ) async {
      await montar(tester);
      await pedirElCodigo(tester);
      expect(find.byType(CampoOTP), findsOneWidget);
      await teclearMonto(tester, '5'); // 505: otro retiro
      await tester.pump();
      expect(find.byType(CampoOTP), findsNothing);
      // El costo que se vio era de otro monto: hay que volver a verlo antes de confirmar.
      expect(
        find.widgetWithText(FilledButton, 'Ver cuánto recibís'),
        findsOneWidget,
      );
    });

    testWidgets(
      '«Cambiar monto o cuenta» vuelve al formulario sin perder lo escrito',
      (tester) async {
        await montar(tester);
        await pedirElCodigo(tester);
        await tester.tap(find.text('Cambiar monto o cuenta'));
        await tester.pump();
        expect(find.byType(CampoOTP), findsNothing);
        expect(find.text('Banco de prueba · ••••\u00A04321'), findsOneWidget);
        expect(find.text(_destino), findsNothing);
        expect(
          find.widgetWithText(FilledButton, 'Confirmar con tu segundo factor'),
          findsOneWidget,
        );
      },
    );

    testWidgets(
      'timeout al pedir el retiro: se reintenta con la MISMA evidencia y la MISMA clave, sin otro código',
      (tester) async {
        await montar(tester, sinRed: {'/billetera/retiros': 1});
        await pedirElCodigo(tester);
        await escribirElCodigo(tester, '123456');
        expect(find.text('Reintentar el retiro'), findsOneWidget);

        await tester.tap(
          find.widgetWithText(FilledButton, 'Reintentar el retiro'),
        );
        await asentar(tester);

        final retiros = pedidos
            .where((p) => p.ruta == '/billetera/retiros')
            .toList();
        expect(retiros, hasLength(2));
        expect(
          retiros[1].cuerpo['evidenciaMfa'],
          retiros[0].cuerpo['evidenciaMfa'],
        );
        expect(retiros[1].clave, retiros[0].clave);
        expect(
          pedidos.where((p) => p.ruta == '/sesiones/desafios'),
          hasLength(1),
        );
        expect(deRuta(r'/verificacion'), hasLength(1));
        expect(find.text('Retiro solicitado'), findsOneWidget);
      },
    );
  });

  group('inválido', () {
    testWidgets(
      'retiro igual reciente (AP-CU11-25): lo explica sin ofrecer reintentar, conserva el monto y al cambiarlo se va',
      (tester) async {
        await montar(
          tester,
          retiro: (a) => a.onPost(
            '/billetera/retiros',
            (s) => s.reply(422, {
              'codigo': 'AP-CU11-25',
              'mensaje': 'texto del servidor',
              'trazaId': 'traza-25',
            }),
          ),
        );
        await pedirElCodigo(tester);
        await escribirElCodigo(tester, '123456');

        expect(find.text('No pedimos otro retiro'), findsOneWidget);
        expect(
          find.textContaining('Ya pediste un retiro igual. Esperá a que'),
          findsOneWidget,
        );
        expect(find.textContaining('texto del servidor'), findsNothing);
        expect(find.textContaining('Algo salió mal'), findsNothing);
        expect(find.text('Reintentar el retiro'), findsNothing);
        expect(find.text('Volver a intentar'), findsNothing);
        expect(find.text('Banco de prueba · ••••\u00A04321'), findsOneWidget);
        // El monto sigue cargado: se puede volver a cotizar sin escribirlo.
        final ver = tester.widget<FilledButton>(
          find.widgetWithText(FilledButton, 'Ver cuánto recibís'),
        );
        expect(ver.onPressed, isNotNull);
        expect(
          pedidos.where((p) => p.ruta == '/billetera/retiros'),
          hasLength(1),
        );

        // Vuelve a leer la lista: el otro retiro pudo salir desde otro teléfono.
        final trasElRechazo = viajes.sublist(
          viajes.lastIndexOf('POST /billetera/retiros') + 1,
        );
        expect(trasElRechazo, contains('GET /billetera/$_cuenta/retiros'));

        // Otro intento con el MISMO importe: el aviso del anterior ya no corresponde.
        await tester.tap(
          find.widgetWithText(FilledButton, 'Ver cuánto recibís'),
        );
        await asentar(tester);
        expect(find.text('No pedimos otro retiro'), findsNothing);
        await tester.tap(
          find.widgetWithText(FilledButton, 'Confirmar con tu segundo factor'),
        );
        await asentar(tester);
        await escribirElCodigo(tester, '123456');
        expect(find.text('No pedimos otro retiro'), findsOneWidget);

        await teclearMonto(tester, '1');
        await tester.pump();
        expect(find.text('No pedimos otro retiro'), findsNothing);
      },
    );

    testWidgets(
      'código equivocado: lo dice, no pide el retiro y ofrece otro código',
      (tester) async {
        await montar(
          tester,
          verificacion: (a) => a.onPost(
            RegExp(r'/sesiones/desafios/[^/]+/verificacion'),
            (s) => s.reply(422, {
              'codigo': 'AP-CU04-04',
              'mensaje': 'Ese codigo ya no sirve.',
              'trazaId': 'traza-1',
            }),
          ),
        );
        await pedirElCodigo(tester);
        await escribirElCodigo(tester, '000000');
        expect(find.text('Ese código no es el correcto'), findsOneWidget);
        expect(pedidos.where((p) => p.ruta == '/billetera/retiros'), isEmpty);
        await tester.tap(
          find.widgetWithText(FilledButton, 'Pedir otro código'),
        );
        await asentar(tester);
        final desafios = pedidos
            .where((p) => p.ruta == '/sesiones/desafios')
            .toList();
        expect(desafios, hasLength(2));
        expect(desafios[0].clave, isNot(desafios[1].clave));
      },
    );

    testWidgets(
      'desafío agotado o ya usado (AP-CU04-08): pide otro, sin perder el monto',
      (tester) async {
        await montar(
          tester,
          verificacion: (a) => a.onPost(
            RegExp(r'/sesiones/desafios/[^/]+/verificacion'),
            (s) => s.reply(422, {
              'codigo': 'AP-CU04-08',
              'mensaje': 'Ese desafio ya se uso.',
              'trazaId': 'traza-2',
            }),
          ),
        );
        await pedirElCodigo(tester);
        await escribirElCodigo(tester, '123456');
        expect(find.text('Ese código ya no sirve'), findsOneWidget);
        expect(
          find.widgetWithText(FilledButton, 'Pedir otro código'),
          findsOneWidget,
        );
      },
    );

    testWidgets(
      'sin conexión a mitad de la verificación: avisa y deja reintentar el mismo código',
      (tester) async {
        await montar(tester, sinRed: {'/verificacion': 1});
        await pedirElCodigo(tester);
        await escribirElCodigo(tester, '123456');
        expect(find.text('Sin conexión'), findsOneWidget);
        expect(pedidos.where((p) => p.ruta == '/billetera/retiros'), isEmpty);
        await tester.tap(
          find.widgetWithText(FilledButton, 'Confirmar y retirar'),
        );
        await asentar(tester);
        expect(find.text('Retiro solicitado'), findsOneWidget);
      },
    );

    testWidgets(
      'sin segundo factor inscripto (AP-CU04-06): dice qué hacer y ofrece activarlo',
      (tester) async {
        await montar(tester, desafioRechazado: (422, 'AP-CU04-06'));
        await pedirElCodigo(tester);
        expect(
          find.text('Todavía no activaste tu segundo factor'),
          findsOneWidget,
        );
        expect(find.text('Activar mi segundo factor'), findsOneWidget);
        expect(find.byType(CampoOTP), findsNothing);
        expect(pedidos.where((p) => p.ruta == '/billetera/retiros'), isEmpty);
      },
    );

    testWidgets(
      'factor recién reinscripto (AP-CU04-11): explica el plazo y no ofrece otro código',
      (tester) async {
        await montar(tester, desafioRechazado: (422, 'AP-CU04-11'));
        await pedirElCodigo(tester);
        expect(
          find.text('Tu segundo factor se activó hace poco'),
          findsOneWidget,
        );
        expect(
          find.widgetWithText(FilledButton, 'Pedir otro código'),
          findsNothing,
        );
      },
    );

    testWidgets(
      'cuenta en espera (AP-CU09-14): dice desde cuándo se puede y no ofrece otro código',
      (tester) async {
        await montar(
          tester,
          desafioRechazado: (422, 'AP-CU09-14'),
          detalleDelRechazo: {'habilitadoDesde': '2026-12-11T13:05:00Z'},
        );
        await pedirElCodigo(tester);
        expect(find.text('Por ahora está en pausa'), findsOneWidget);
        expect(
          find.textContaining('desde el 11 dic 2026, 09:05 (La Paz)'),
          findsOneWidget,
        );
        expect(
          find.widgetWithText(FilledButton, 'Pedir otro código'),
          findsNothing,
        );
        expect(find.byType(CampoOTP), findsNothing);
      },
    );

    testWidgets(
      'sin código por ahora (AP-CU04-17): dice que no se hizo nada, desde cuándo pedir otro y ofrece el autenticador',
      (tester) async {
        await montar(
          tester,
          desafioRechazado: (422, 'AP-CU04-17'),
          // Con segundos: 13:04 todavía no se puede, así que se dice 13:05.
          detalleDelRechazo: {'desde': '2026-12-11T13:04:20.123456Z'},
        );
        await pedirElCodigo(tester);
        expect(find.text('Todavía no se hizo nada'), findsOneWidget);
        expect(
          find.textContaining(
            Fecha.formatear(
              DateTime.parse('2026-12-11T13:05:00Z').toIso8601String(),
            ),
          ),
          findsOneWidget,
        );
        expect(find.text('Activar mi autenticador'), findsOneWidget);
        expect(find.byType(CampoOTP), findsNothing);
        expect(pedidos.where((p) => p.ruta == '/billetera/retiros'), isEmpty);
      },
    );

    testWidgets(
      'el servidor rechaza el retiro (422): descarta la evidencia y pide empezar de nuevo',
      (tester) async {
        await montar(
          tester,
          retiro: (a) => a.onPost(
            '/billetera/retiros',
            (s) => s.reply(422, {
              'codigo': 'AP-CU11-07',
              'mensaje': 'MFA invalido.',
              'trazaId': 'traza-3',
            }),
          ),
        );
        await pedirElCodigo(tester);
        await escribirElCodigo(tester, '123456');
        // No hay «reintentar con la misma evidencia»: se gastó. Y el rechazo liberó la clave a
        // la que estaba atada la cotización: se vuelve a ver el costo antes de confirmar.
        expect(find.text('Reintentar el retiro'), findsNothing);
        expect(
          find.widgetWithText(FilledButton, 'Confirmar con tu segundo factor'),
          findsNothing,
        );
        expect(
          find.widgetWithText(FilledButton, 'Ver cuánto recibís'),
          findsOneWidget,
        );
      },
    );
  });
}
