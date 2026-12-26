import 'dart:async';

import 'package:aportaya_movil/app.dart';
import 'package:aportaya_movil/dominio/puertos/almacen_seguro.dart';
import 'package:aportaya_movil/infraestructura/capacidades.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:aportaya_movil/proveedores/capacidades.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// El enlace `aportaya://` con la app **abierta** (F12.1, intermitente de iOS en caliente,
/// docs/trabajo/2026-12-05-deep-link-intermitente).
///
/// No usa `router.go(...)` como `deep_link_test.dart`: entrega el enlace por el mismo
/// contrato que usa el SO, el mensaje `pushRouteInformation` del canal
/// `flutter/navigation` — lo que manda el engine y, desde el arreglo, `SceneDelegate.swift`
/// directamente. Monta la app real (`AppAportaYa`), con su apertura de marca y su
/// hidratación de sesión, porque el enlace puede llegar antes de que exista el enrutador.
///
/// Los códigos son **sintéticos** (forma válida, valor inventado): el código real de una
/// invitación lleva un secreto y nunca va a un test ni a un log.
void main() {
  const codigoA =
      '32345678-1234-4234-8234-123456789abc.'
      'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa';
  const codigoB =
      '42345678-1234-4234-8234-123456789abc.'
      'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb';
  const invitacion = 'Invitación al grupo';

  Widget app(AlmacenSeguro almacen) => ProviderScope(
    retry: (retryCount, error) => null,
    overrides: [
      almacenSeguroProvider.overrideWithValue(almacen),
      capacidadesProvider.overrideWithValue(
        capacidadesDeLaPlataforma(forzarIOSParaPruebas: true),
      ),
    ],
    child: const AppAportaYa(),
  );

  /// Lo que hace el SO con la app abierta: `pushRouteInformation` por `flutter/navigation`.
  Future<void> entregarEnlaceDelSO(WidgetTester tester, String enlace) async {
    final mensaje = const JSONMethodCodec().encodeMethodCall(
      MethodCall('pushRouteInformation', <String, Object?>{'location': enlace}),
    );
    await tester.binding.defaultBinaryMessenger.handlePlatformMessage(
      SystemChannels.navigation.name,
      mensaje,
      (_) {},
    );
  }

  String rutaActual(WidgetTester tester) => GoRouter.of(
    tester.element(find.byType(Navigator).first),
  ).state.uri.toString();

  Future<void> abrirEnLaPortada(WidgetTester tester) async {
    await tester.pumpWidget(app(AlmacenEnMemoria()));
    await tester.pumpAndSettle();
    expect(find.text(TextosIdentidad.portadaCrearCuenta), findsOneWidget);
  }

  group('correcto', () {
    // En el navegador, el enlace con el que se entra está en la barra hasta que se dibuja la
    // apertura; después la barra queda en `/`.
    testWidgets('en el navegador, el enlace de entrada llega al ingreso', (
      tester,
    ) async {
      final almacen = _AlmacenLento();
      tester.platformDispatcher.defaultRouteNameTestValue = '/g/$codigoA';
      addTearDown(tester.platformDispatcher.clearDefaultRouteNameTestValue);
      await tester.pumpWidget(app(almacen));
      // Sin Navigator en la apertura, la web tira un error de foco al pasar a la app.
      expect(find.byType(Navigator), findsOneWidget);
      expect(tester.takeException(), isNull);
      tester.platformDispatcher.defaultRouteNameTestValue = '/';
      almacen.listo.complete();
      await tester.pumpAndSettle();
      expect(
        Uri.parse(rutaActual(tester)).queryParameters['volver'],
        '/g/$codigoA',
      );
    });

    for (final ilegible in ['::::', 'http://[mal']) {
      testWidgets('en el navegador, «$ilegible» va a la portada', (
        tester,
      ) async {
        tester.platformDispatcher.defaultRouteNameTestValue = ilegible;
        addTearDown(tester.platformDispatcher.clearDefaultRouteNameTestValue);
        final almacen = _AlmacenLento();
        await tester.pumpWidget(app(almacen));
        tester.platformDispatcher.defaultRouteNameTestValue = '/';
        almacen.listo.complete();
        await tester.pumpAndSettle();
        expect(find.text(TextosIdentidad.portadaCrearCuenta), findsOneWidget);
      });
    }

    testWidgets('con la portada abierta, el enlace del SO abre la invitación', (
      tester,
    ) async {
      await abrirEnLaPortada(tester);

      await entregarEnlaceDelSO(tester, 'aportaya://unirse/$codigoA');
      await tester.pumpAndSettle();

      expect(rutaActual(tester), '/pasanaku/unirse/$codigoA');
      expect(find.text(invitacion), findsOneWidget);
      expect(find.text('Ingresar'), findsOneWidget);
    });
  });

  group('límite', () {
    testWidgets(
      'el mismo enlace entregado dos veces deja una sola invitación',
      (tester) async {
        await abrirEnLaPortada(tester);

        await entregarEnlaceDelSO(tester, 'aportaya://unirse/$codigoA');
        await entregarEnlaceDelSO(tester, 'aportaya://unirse/$codigoA');
        await tester.pumpAndSettle();

        expect(rutaActual(tester), '/pasanaku/unirse/$codigoA');
        expect(find.text(invitacion), findsOneWidget);
      },
    );

    testWidgets('dos enlaces seguidos: gana el último que entregó el SO', (
      tester,
    ) async {
      await abrirEnLaPortada(tester);

      await entregarEnlaceDelSO(tester, 'aportaya://unirse/$codigoA');
      await tester.pumpAndSettle();
      await entregarEnlaceDelSO(tester, 'aportaya://unirse/$codigoB');
      await tester.pumpAndSettle();

      expect(rutaActual(tester), '/pasanaku/unirse/$codigoB');
      expect(find.text(invitacion), findsOneWidget);
    });

    testWidgets(
      'el enlace que llega mientras se hidrata la sesión (sin enrutador todavía) '
      'abre la invitación al terminar',
      (tester) async {
        final almacen = _AlmacenQueEspera();
        await tester.pumpWidget(app(almacen));
        await tester.pump();
        // La apertura de marca ya pinta (el engine ya «mostró el primer cuadro») y el
        // enrutador todavía no existe: la sesión sigue hidratándose.
        expect(find.byType(Router<Object>), findsNothing);

        await entregarEnlaceDelSO(tester, 'aportaya://unirse/$codigoA');
        await tester.pump();
        expect(tester.takeException(), isNull);

        almacen.liberar();
        await tester.pumpAndSettle();

        expect(rutaActual(tester), '/pasanaku/unirse/$codigoA');
        expect(find.text(invitacion), findsOneWidget);
      },
    );
  });

  group('inválido', () {
    testWidgets('un esquema ajeno no abre la invitación ni rompe la app', (
      tester,
    ) async {
      await abrirEnLaPortada(tester);

      await entregarEnlaceDelSO(tester, 'otraapp://unirse/$codigoA');
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(find.text(invitacion), findsNothing);
    });

    testWidgets('un código mal formado no muestra la invitación como válida', (
      tester,
    ) async {
      await abrirEnLaPortada(tester);

      await entregarEnlaceDelSO(tester, 'aportaya://unirse/no-es-un-codigo');
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(find.text('Ingresar'), findsNothing);
    });
  });
}

/// Almacén que retiene la lectura hasta [liberar]: deja a la app en la apertura de marca,
/// hidratando la sesión, el tiempo que la prueba necesite. Sin plazos ni esperas fijas.
class _AlmacenQueEspera extends AlmacenEnMemoria {
  final _puerta = Completer<void>();
  void liberar() => _puerta.complete();
  @override
  Future<String?> leer(String clave) async {
    await _puerta.future;
    return super.leer(clave);
  }
}

/// La sesión tarda en leerse: mientras tanto se ve la apertura.
class _AlmacenLento extends AlmacenEnMemoria {
  final listo = Completer<void>();
  @override
  Future<String?> leer(String clave) async {
    await listo.future;
    return super.leer(clave);
  }
}
