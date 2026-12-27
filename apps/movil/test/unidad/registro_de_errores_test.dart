import 'dart:async';

import 'package:dio/dio.dart';
import 'package:fake_async/fake_async.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import 'package:aportaya_movil/dominio/envio_de_errores.dart';
import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/dominio/registro_de_errores.dart';

ErrorParaRegistrar _error([String pantalla = '/a']) =>
    ErrorParaRegistrar(tipo: 'StateError', pantalla: pantalla, pasos: []);

void main() {
  group('CU-189 · qué se cuenta de un error', () {
    test('la pantalla queda sin identificadores ni parámetros', () {
      expect(pantallaSinDatos('/billetera/recargar'), '/billetera/recargar');
      expect(
        pantallaSinDatos('/grupos/3fa85f64-5717-4562-b3fc-2c963f66afa6/turnos'),
        '/grupos/:id/turnos',
      );
      expect(pantallaSinDatos('/grupos/:grupoId'), '/grupos/:id');
      expect(
        pantallaSinDatos('/usuarios/4821934?tel=70011223'),
        '/usuarios/:id',
      );
    });

    test('el mensaje no sale por ningún lado', () {
      final e = describirError(
        StateError('No se encontró a Ana Prueba, 4821934, Bs 1.500,00'),
        StackTrace.fromString(
          'Ana Prueba 4821934\n'
          '#0      Billetera.abrir (package:aportaya_movil/x/billetera.dart:10:5)\n'
          '#1      main.<anonymous closure> (file:///x/principal.dart:3)',
        ),
        '/billetera',
      );
      final json = e.aJson(
        superficie: 'APP_ANDROID',
        version: '1',
        plataforma: 'android',
        sesionId: 'x',
      );
      expect(json['tipo'], 'StateError');
      expect(json['pasos'], [
        'Billetera.abrir (billetera.dart:10:5)',
        'main.<anonimo> (principal.dart:3)',
      ]);
      expect('$json', isNot(matches('Ana|4821934|1.500')));
    });

    test('lee la pila de la app compilada para la web', () {
      expect(
        pasosDe(
          StackTrace.fromString(
            'Error\n    at Object.b (https://x.test/main.dart.js?v=1:12:34)',
          ),
        ),
        ['Object.b (main.dart.js:12:34)'],
      );
    });

    test('del error de la API salen el código y la traza', () {
      final e = describirError(
        ErrorDeApi(
          codigo: 'AP-CU12-08',
          trazaId: '0123456789abcdef0123456789abcdef',
          estado: 422,
        ),
        null,
        '/a',
      );
      expect(
        (e.tipo, e.codigo, e.correlacion),
        ('ErrorDeApi', 'AP-CU12-08', '0123456789abcdef0123456789abcdef'),
      );
    });

    test('la sesión es un UUID v4 nuevo cada vez', () {
      final a = nuevaSesionDeErrores();
      expect(
        a,
        matches(
          r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$',
        ),
      );
      expect(nuevaSesionDeErrores(), isNot(a));
    });
  });

  group('CU-189 · el registro no molesta', () {
    test('un error en bucle es un solo envío, con su cuenta', () {
      fakeAsync((reloj) {
        final enviados = <ErrorParaRegistrar>[];
        final r = RegistroDeErrores(enviar: (e) async => enviados.add(e));
        for (var i = 0; i < 5000; i++) {
          r.anotar(StateError('x'), null);
        }
        expect(enviados, isEmpty);
        reloj.elapse(const Duration(seconds: 5));
        expect(enviados.single.veces, 1000);
      });
    });

    test('un arranque no pasa su máximo de envíos', () {
      fakeAsync((reloj) {
        var enviados = 0;
        final r = RegistroDeErrores(
          enviar: (_) async => enviados++,
          maximoDeEnvios: 3,
        );
        for (final p in ['/a', '/b', '/c', '/d', '/e']) {
          r
            ..pantalla = (() => p)
            ..anotar(StateError('x'), null);
          reloj.elapse(const Duration(seconds: 5));
        }
        expect(enviados, 3);
      });
    });

    test('si falla el envío o saber la pantalla, no lanza', () {
      fakeAsync((reloj) {
        final sinAtrapar = <Object>[];
        runZonedGuarded(() {
          final r = RegistroDeErrores(enviar: (_) => throw StateError('caído'))
            ..anotar(StateError('x'), null);
          r
            ..pantalla = (() => throw StateError('sin enrutador'))
            ..anotar(StateError('y'), null);
          reloj.elapse(const Duration(seconds: 5));
        }, (e, _) => sinAtrapar.add(e));
        expect(sinAtrapar, isEmpty);
      });
    });
  });

  group('CU-189 · el envío', () {
    test('manda el contrato y ninguna credencial', () async {
      final doble = Dio();
      final adaptador = DioAdapter(dio: doble);
      RequestOptions? pedido;
      adaptador.onPost('/plataforma/errores-de-cliente', (s) {
        s.replyCallback(202, (RequestOptions r) {
          pedido = r;
          return '';
        });
      }, data: Matchers.any);
      await envioDeErrores(
        base: 'https://app.ejemplo.test/api/v1',
        adaptador: adaptador,
        superficie: 'APP_ANDROID',
      )(_error());
      expect(
        pedido!.headers.keys.map((k) => k.toLowerCase()),
        isNot(contains('authorization')),
      );
      final cuerpo = pedido!.data as Map;
      expect(cuerpo.keys.toSet(), {
        'superficie',
        'version',
        'plataforma',
        'sesionId',
        'pantalla',
        'tipo',
        'pasos',
        'veces',
      });
      expect(cuerpo['version'], matches(r'^[0-9A-Za-z.+-]{1,40}$'));
    });

    test('solo cuenta donde la app se distribuye', () {
      expect(
        superficieDe(web: true, plataforma: TargetPlatform.android),
        'APP_WEB',
      );
      expect(
        superficieDe(web: false, plataforma: TargetPlatform.iOS),
        'APP_IOS',
      );
      expect(
        superficieDe(web: false, plataforma: TargetPlatform.linux),
        isNull,
      );
    });
  });

  testWidgets('la pantalla es la ruta declarada, no la que se abrió', (
    tester,
  ) async {
    final enrutador = GoRouter(
      initialLocation: '/grupos/secreto-de-ana',
      routes: [
        GoRoute(path: '/grupos/:id', builder: (_, _) => const SizedBox()),
      ],
    );
    addTearDown(enrutador.dispose);
    await tester.pumpWidget(
      WidgetsApp.router(
        color: const Color(0xFF000000),
        routerConfig: enrutador,
      ),
    );
    final r = RegistroDeErrores(enviar: (_) async {});
    expect(r.pantalla(), '/arranque');
    r.seguir(() => enrutador);
    expect(r.pantalla(), '/grupos/:id');
  });

  test('escuchar errores no le quita a Flutter lo que ya hacía', () {
    fakeAsync((reloj) {
      final previoMarco = FlutterError.onError;
      final previoPlataforma = PlatformDispatcher.instance.onError;
      addTearDown(() {
        FlutterError.onError = previoMarco;
        PlatformDispatcher.instance.onError = previoPlataforma;
      });
      final mostrados = <Object>[];
      FlutterError.onError = (d) => mostrados.add(d.exception);
      PlatformDispatcher.instance.onError = null;
      final enviados = <String>[];
      escucharErrores(
        RegistroDeErrores(enviar: (e) async => enviados.add(e.tipo)),
      );
      FlutterError.onError!(FlutterErrorDetails(exception: StateError('uno')));
      FlutterError.onError!(
        FlutterErrorDetails(exception: RangeError('dos'), silent: true),
      );
      final atendido = PlatformDispatcher.instance.onError!(
        const FormatException('tres'),
        StackTrace.empty,
      );
      reloj.elapse(const Duration(seconds: 5));
      expect(mostrados, hasLength(2));
      expect(atendido, isFalse);
      expect(enviados, ['StateError', 'FormatException']);
    });
  });
}
