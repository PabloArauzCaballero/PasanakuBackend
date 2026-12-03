import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/app.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/verificacion_contrato.dart';
import 'package:aportaya_movil/infraestructura/capacidades.dart';
import 'package:aportaya_movil/pantallas/identidad/continuar_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/pasos_alta/paso_cuenta.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:aportaya_movil/proveedores/bloqueo.dart';
import 'package:aportaya_movil/proveedores/capacidades.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// Pedido de Pablo (2026-12-03): «necesito que con solo poner el correo te deje
/// continuar el proceso». El servidor está simulado con el adaptador de Dio (doble
/// declarado, regla 65) en tres niveles: el contrato es `POST
/// /usuarios/verificaciones/correo` y su confirmación (`identidad.yaml`). Falta
/// verificarlo contra el servicio `identidad` real.
const _correo = 'persona.sintetica@example.invalid';
const _id = 'dddddddd-0000-4000-8000-0000000000a1';
const _pedir = '/usuarios/verificaciones/correo';
const _confirmar = '/usuarios/verificaciones/correo/$_id/confirmacion';

class _Escenario {
  _Escenario(this.container, this.adaptador, this.pedidos, this.avanzar);
  final ProviderContainer container;
  final DioAdapter adaptador;
  final List<String> pedidos;
  final void Function(Duration) avanzar;
  EstadoAlta get alta => container.read(altaProvider);
  int get pedidosDeCodigo => pedidos.where((p) => p == _pedir).length;
}

void main() {
  Future<_Escenario> abrir(
    WidgetTester tester, {
    Duration demora = Duration.zero,
  }) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    final pedidos = <String>[];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.method == 'POST') pedidos.add(o.path);
          h.next(o);
        },
      ),
    );
    adaptador.onPost(
      _pedir,
      (s) => s.reply(202, {
        'verificacionId': _id,
        'destinoEnmascarado': 'pe***@example.invalid',
        'expiraEn': '2099-01-01T00:00:00Z',
      }, delay: demora),
      data: Matchers.any,
    );
    var instante = DateTime.utc(2026, 12, 3, 12);
    final sesion = await sesionAnonimaDePrueba();
    addTearDown(sesion.dispose);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          sesionProvider.overrideWithValue(sesion),
          relojDeSesionProvider.overrideWithValue(() => instante),
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(dio),
          capacidadesProvider.overrideWithValue(
            capacidadesDeLaPlataforma(forzarIOSParaPruebas: true),
          ),
          verificacionContratoProvider.overrideWith(
            (_) async => EstadoContrato.compatible,
          ),
        ],
        child: const AppAportaYa(inicial: rutaContinuarAlta),
      ),
    );
    await tester.pump();
    await tester.pumpAndSettle();
    return _Escenario(
      ProviderScope.containerOf(tester.element(find.byType(AppAportaYa))),
      adaptador,
      pedidos,
      (d) => instante = instante.add(d),
    );
  }

  Future<void> escribirCorreo(WidgetTester tester, String correo) async {
    await tester.enterText(
      find.descendant(
        of: find.bySemanticsLabel(RegExp('^${TextosIdentidad.correo}')),
        matching: find.byType(TextField),
      ),
      correo,
    );
    // Escribir el correo olvida lo guardado (tope de 3 s sobre el almacén).
    await tester.pump(const Duration(seconds: 4));
  }

  Future<void> enviar(WidgetTester tester) async {
    final boton = find.text(TextosContinuarAlta.enviarCodigo);
    await tester.ensureVisible(boton);
    await tester.tap(boton);
  }

  Future<void> escribirCodigo(WidgetTester tester, String codigo) async {
    // Seis casillas; pegar el código entero en la primera lo reparte (como el
    // autocompletado del teclado con el código del correo).
    await tester.enterText(
      find
          .descendant(
            of: find.byType(CampoOTP),
            matching: find.byType(TextField),
          )
          .first,
      codigo,
    );
    await tester.pumpAndSettle();
  }

  void confirmacion(_Escenario e, int estado, Map<String, Object> cuerpo) => e
      .adaptador
      .onPost(_confirmar, (s) => s.reply(estado, cuerpo), data: Matchers.any);

  group('correcto', () {
    testWidgets(
      'con solo el correo se manda el código y se pasa a confirmarlo',
      (tester) async {
        final e = await abrir(tester);
        // Solo el correo: no hay campo de celular ni de contraseña.
        expect(find.text(TextosIdentidad.telefono), findsNothing);
        await escribirCorreo(tester, _correo);
        await enviar(tester);
        await tester.pumpAndSettle();

        expect(e.pedidosDeCodigo, 1);
        expect(e.alta.paso, PasoAlta.correo);
        expect(e.alta.datos.correo, _correo);
      },
    );

    testWidgets(
      'al confirmar, el alta salta al paso pendiente con lo cargado y '
      'sin contraseña guardada',
      (tester) async {
        final e = await abrir(tester);
        confirmacion(e, 200, {
          'verificada': true,
          'onboardingIncompleto': true,
          'borrador': {
            'correo': _correo,
            'telefonoE164': '+59170000001',
            'nombres': 'Persona',
            'apellidos': 'Sintética',
            'pasoPendiente': 'actividad',
          },
        });
        await escribirCorreo(tester, _correo);
        await enviar(tester);
        await tester.pumpAndSettle();
        await escribirCodigo(tester, '654321');

        expect(e.alta.paso, PasoAlta.actividad);
        expect(e.alta.datos.nombres, 'Persona');
        expect(e.alta.datos.telefono, '+59170000001');
        expect(e.alta.codigoConfirmado, isTrue);
        expect(e.alta.contrasena, isEmpty);
      },
    );
  });

  group('límite', () {
    testWidgets('doble toque manda un solo pedido (botón bloqueado)', (
      tester,
    ) async {
      final e = await abrir(tester, demora: const Duration(seconds: 2));
      await escribirCorreo(tester, _correo);
      await enviar(tester);
      await tester.pump();
      await enviar(tester);
      await tester.pump(const Duration(seconds: 3));
      await tester.pumpAndSettle();

      expect(e.pedidosDeCodigo, 1);
      expect(e.alta.paso, PasoAlta.correo);
    });

    testWidgets('sin borrador en el servidor vuelve al paso 1 con el correo '
        'confirmado y lo dice', (tester) async {
      final e = await abrir(tester);
      confirmacion(e, 200, {'verificada': true, 'onboardingIncompleto': false});
      await escribirCorreo(tester, _correo);
      await enviar(tester);
      await tester.pumpAndSettle();
      await escribirCodigo(tester, '654321');

      expect(e.alta.paso, PasoAlta.cuenta);
      expect(e.alta.codigoConfirmado, isTrue);
      expect(find.byType(PasoCuenta), findsOneWidget);
      expect(find.text(TextosContinuarAlta.sinBorradorTitulo), findsOneWidget);
      expect(e.alta.datos.nombres, isEmpty);
    });

    testWidgets(
      'salir de la app a mitad del envío y volver: no se traba, no se '
      'bloquea y sigue al código',
      (tester) async {
        final e = await abrir(tester, demora: const Duration(seconds: 2));
        await escribirCorreo(tester, _correo);
        await enviar(tester);
        await tester.pump();
        expect(e.alta.enviandoCodigo, isTrue);

        final b = tester.binding;
        b.handleAppLifecycleStateChanged(AppLifecycleState.hidden);
        b.handleAppLifecycleStateChanged(AppLifecycleState.paused);
        e.avanzar(const Duration(minutes: 3));
        b.handleAppLifecycleStateChanged(AppLifecycleState.hidden);
        b.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
        b.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
        await tester.pump(const Duration(seconds: 3));
        await tester.pumpAndSettle();

        expect(e.container.read(bloqueoProvider).bloqueada, isFalse);
        expect(e.alta.enviandoCodigo, isFalse);
        expect(e.alta.paso, PasoAlta.correo);
        expect(e.pedidosDeCodigo, 1);
      },
    );
  });

  group('inválido', () {
    testWidgets('un correo mal escrito no manda nada y se señala en el campo', (
      tester,
    ) async {
      final e = await abrir(tester);
      await escribirCorreo(tester, 'no-es-un-correo');
      await enviar(tester);
      await tester.pumpAndSettle();

      expect(e.pedidosDeCodigo, 0);
      expect(e.alta.paso, PasoAlta.cuenta);
    });

    testWidgets(
      'correo con cuenta terminada: no retoma, ofrece iniciar sesión',
      (tester) async {
        final e = await abrir(tester);
        e.adaptador.onPost(
          _pedir,
          (s) => s.reply(422, {
            'codigo': 'AP-CU01-03',
            'mensaje': 'Ya hay una cuenta con ese correo.',
            'trazaId': 't-cuenta',
            'detalle': {'campo': 'correo'},
          }),
          data: Matchers.any,
        );
        await escribirCorreo(tester, _correo);
        await enviar(tester);
        await tester.pumpAndSettle();

        expect(e.alta.paso, PasoAlta.cuenta);
        expect(e.alta.verificacionCorreoId, isNull);
        expect(
          find.text(TextosContinuarAlta.cuentaExistenteTitulo),
          findsOneWidget,
        );
        final iniciar = find.text(TextosContinuarAlta.iniciarSesion);
        await tester.ensureVisible(iniciar);
        await tester.tap(iniciar);
        await tester.pumpAndSettle();
        expect(find.text(TextosContinuarAlta.enviarCodigo), findsNothing);
        expect(find.text(TextosContinuarAlta.enlace), findsOneWidget);
      },
    );

    testWidgets('código incorrecto: error, sin datos de nadie y se puede '
        'reintentar', (tester) async {
      final e = await abrir(tester);
      confirmacion(e, 422, {
        'codigo': 'AP-CU01-09',
        'mensaje': 'El código no es correcto.',
        'trazaId': 't-codigo',
      });
      await escribirCorreo(tester, _correo);
      await enviar(tester);
      await tester.pumpAndSettle();
      await escribirCodigo(tester, '000000');

      expect(e.alta.paso, PasoAlta.correo);
      expect(e.alta.codigoConfirmado, isFalse);
      expect(e.alta.errorCodigo, isNotNull);
      expect(e.alta.datos.nombres, isEmpty);
      expect(e.alta.verificandoCodigo, isFalse);
    });

    testWidgets('verificación inexistente o vencida: error y nada restaurado', (
      tester,
    ) async {
      final e = await abrir(tester);
      confirmacion(e, 422, {
        'codigo': 'AP-CU01-09',
        'mensaje': 'El código no existe.',
        'trazaId': 't-inexistente',
      });
      await escribirCorreo(tester, _correo);
      await enviar(tester);
      await tester.pumpAndSettle();
      await escribirCodigo(tester, '123456');

      expect(e.alta.codigoConfirmado, isFalse);
      expect(e.alta.paso, PasoAlta.correo);
      expect(e.alta.datos.numeroDocumento, isEmpty);
    });
  });
}
