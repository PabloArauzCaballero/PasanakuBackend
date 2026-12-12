import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/identidad/continuar_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/verificacion_correo.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_registro.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_alta.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// Retomar el alta con solo el correo (pedido de Pablo, 2026-12-03). El servidor
/// está simulado con el adaptador de Dio (doble declarado, regla 65): el contrato es
/// `POST /usuarios/verificaciones/correo` (`identidad.yaml` 2.2.0), que ya NO distingue un correo con cuenta de uno
/// libre (F1.L4.M13: misma respuesta, y al dueño se le avisa). Falta verificarlo contra el servicio `identidad` real
/// (sin Docker en el contenedor de esta sesión).
const _correo = 'persona.sintetica@example.invalid';
const _ruta = '/usuarios/verificaciones/correo';

void main() {
  ({ProviderContainer c, DioAdapter adaptador}) preparar() {
    final (:dio, :adaptador) = dioSimulado();
    final c = ProviderContainer(
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
      ],
    );
    addTearDown(c.dispose);
    return (c: c, adaptador: adaptador);
  }

  Future<VerificacionCorreoException> rechazo(
    DioAdapter adaptador,
    ProviderContainer c,
    Map<String, Object> cuerpo,
  ) async {
    adaptador.onPost(_ruta, (s) => s.reply(422, cuerpo), data: Matchers.any);
    try {
      await c.read(verificacionCorreoProvider).solicitar(_correo);
    } on VerificacionCorreoException catch (e) {
      return e;
    }
    fail('el servidor rechazó y no se informó');
  }

  group('VerificacionCorreoException conserva código y campo', () {
    test('correcto: el rechazo conserva código, campo y traza', () async {
      final (:c, :adaptador) = preparar();
      final e = await rechazo(adaptador, c, {
        'codigo': 'AP-CU01-09',
        'mensaje': 'Ese código no coincide.',
        'trazaId': 't-cuenta',
        'detalle': {'campo': 'codigo'},
      });
      expect(e.codigo, 'AP-CU01-09');
      expect(e.campo, 'codigo');
      expect(e.trazaId, 't-cuenta');
    });

    test('límite: un servidor anterior que aún responde AP-CU01-03 no cambia '
        'el camino: es un rechazo más, con su código y su campo', () async {
      final (:c, :adaptador) = preparar();
      final e = await rechazo(adaptador, c, {
        'codigo': 'AP-CU01-03',
        'mensaje': 'Ya hay una cuenta con ese teléfono.',
        'trazaId': 't-tel',
        'detalle': {'campo': 'telefono'},
      });
      expect(e.codigo, 'AP-CU01-03');
      expect(e.campo, 'telefono');
    });

    test('inválido: tope de códigos (AP-CU01-08) no se confunde', () async {
      final (:c, :adaptador) = preparar();
      final e = await rechazo(adaptador, c, {
        'codigo': 'AP-CU01-08',
        'mensaje': 'Alcanzaste el límite de códigos por hora.',
        'trazaId': 't-tope',
      });
      expect(e.codigo, 'AP-CU01-08');
      expect(e.mensaje, isNotEmpty);
    });
  });

  group('la contraseña se elige al final cuando se retomó', () {
    Future<ProviderContainer> enElContrato(
      WidgetTester tester,
      void Function(AltaNotifier) armar,
    ) async {
      tester.view.physicalSize = const Size(1170, 2532);
      tester.view.devicePixelRatio = 3;
      addTearDown(tester.view.reset);
      final (:c, adaptador: _) = preparar();
      armar(c.read(altaProvider.notifier));
      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: c,
          child: MaterialApp(
            theme: temaDesde(Tokens.claro, Brightness.light),
            home: const PantallaDeRegistro(continuar: true),
          ),
        ),
      );
      await tester.pumpAndSettle();
      return c;
    }

    /// Lo que deja confirmar el código con un borrador: el paso pendiente y lo
    /// cargado, sin clave (el borrador no la guarda).
    void retomadoEnElContrato(AltaNotifier alta) {
      alta.state = alta.state.restaurarDesdeBorrador(
        BorradorOnboarding(
          correo: _correo,
          telefonoE164: '+59170000001',
          nombres: 'Persona',
          pasoPendiente: BorradorOnboardingPasoPendienteEnum.contrato,
        ),
      );
    }

    Finder campoClave() => find.descendant(
      of: find.bySemanticsLabel(RegExp('^${TextosDelAlta.claveNueva}')),
      matching: find.byType(TextField),
    );

    // H6 (2026-12-04): la clave al final también se repite.
    Finder campoRepetida() => find.descendant(
      of: find.bySemanticsLabel(RegExp('^${TextosDelAlta.claveRepetida}')),
      matching: find.byType(TextField),
    );

    Future<void> continuar(WidgetTester tester) async {
      final boton = find.text(TextosIdentidad.continuar);
      await tester.ensureVisible(boton);
      await tester.tap(boton);
      await tester.pumpAndSettle();
    }

    testWidgets('correcto: sin clave, el contrato la pide primero y con una '
        'válida muestra el contrato', (tester) async {
      final c = await enElContrato(tester, retomadoEnElContrato);
      expect(c.read(altaProvider).paso, PasoAlta.contrato);
      expect(find.text(TextosContinuarAlta.claveAlFinalTitulo), findsOneWidget);
      expect(find.textContaining('Último paso:'), findsNothing);

      await tester.enterText(campoClave(), 'Mar-de-nubes-27');
      await tester.enterText(campoRepetida(), 'Mar-de-nubes-27');
      await continuar(tester);

      expect(c.read(altaProvider).contrasena, 'Mar-de-nubes-27');
      expect(find.textContaining('Último paso:'), findsOneWidget);
    });

    testWidgets('límite: una clave corta no pasa y no se guarda', (
      tester,
    ) async {
      final c = await enElContrato(tester, retomadoEnElContrato);
      await tester.enterText(campoClave(), 'corta');
      await continuar(tester);

      expect(find.text(TextosDelAlta.claveCorta), findsOneWidget);
      expect(c.read(altaProvider).contrasena, isEmpty);
      expect(find.textContaining('Último paso:'), findsNothing);
    });

    testWidgets('inválido: una clave con el celular adentro se rechaza acá', (
      tester,
    ) async {
      final c = await enElContrato(tester, retomadoEnElContrato);
      await tester.enterText(campoClave(), 'abc70000001xyz');
      await continuar(tester);

      expect(find.text(TextosDelAlta.claveConTelefono), findsOneWidget);
      expect(c.read(altaProvider).contrasena, isEmpty);
    });

    testWidgets('la verificación desde adentro (cuenta ya creada) no pide '
        'clave', (tester) async {
      await enElContrato(tester, (alta) {
        alta.empezarSoloVerificacion();
        alta.siguiente();
        alta.siguiente();
      });
      expect(find.text(TextosContinuarAlta.claveAlFinalTitulo), findsNothing);
    });
  });
}
