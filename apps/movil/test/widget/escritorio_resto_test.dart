import 'dart:convert';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/navegacion/escritorio/columna_de_entrada.dart';
import 'package:aportaya_movil/navegacion/escritorio/corte.dart';
import 'package:aportaya_movil/navegacion/escritorio/menu_lateral.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:aportaya_movil/navegacion/escritorio/shell_a_la_vista.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_bienvenida.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_contrato.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_mfa.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_pautas_de_fotos.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_portada.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_registro.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_sesion.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_tour.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_unirse.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_estado_de_verificacion.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_verificar_identidad.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_escanear.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import '../escritorio_comun.dart';

/// La app real como en la web, a [ancho] × 900, abierta en [ruta].
Future<GoRouter> abrirEnLaWeb(
  WidgetTester t,
  String ruta,
  double ancho, {
  bool conSesion = true,
  Brightness brillo = Brightness.light,
}) async {
  t.view.physicalSize = Size(ancho, 900);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final router = crearEnrutador(
    inicial: ruta,
    sesion: conSesion
        ? await _sesionConUsuario()
        : await sesionAnonimaDePrueba(),
  );
  await t.pumpWidget(
    ProviderScope(
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
        themeMode: brillo == Brightness.dark ? ThemeMode.dark : ThemeMode.light,
        routerConfig: router,
        builder: (c, app) => comoEnLaWeb(router, app!),
      ),
    ),
  );
  await t.pumpAndSettle();
  return router;
}

/// Sesión con un usuario sintético en el token (la verificación de sesión lo necesita).
Future<Sesion> _sesionConUsuario() async {
  String parte(Map<String, Object> m) =>
      base64Url.encode(utf8.encode(jsonEncode(m))).replaceAll('=', '');
  final token =
      '${parte({'alg': 'none'})}.'
      '${parte({
        'sub': 'usuario-sintetico',
        'permisos': ['BILLETERA_VER'],
      })}.firma';
  final sesion = Sesion(
    AlmacenEnMemoria(),
    () => DateTime.utc(2026, 10, 11, 12),
  );
  await sesion.abrir(acceso: token, refresco: 'refresco-sintetico');
  return sesion;
}

/// CORR-D2: el resto de las pantallas de la web del participante en escritorio. Cada ruta
/// de arriba (fuera del shell) tiene su composición: menú, columna de entrada o marco.
void main() {
  group('clasificación', () {
    const conMenu = ComposicionDeEscritorio.conMenu;
    const entrada = ComposicionDeEscritorio.entrada;
    const marco = ComposicionDeEscritorio.marco;
    const esperado = <String, ComposicionDeEscritorio>{
      // Con sesión, abiertas desde el ciclo central.
      '/sesion/verificacion': conMenu,
      '/identidad/verificar': conMenu,
      '/identidad/requerida': conMenu,
      '/pasanaku/escanear': conMenu,
      '/notificaciones/bandeja': conMenu,
      '/alianzas/tienda': conMenu,
      // Entrada: se ven sin sesión o durante el alta.
      '/portada': entrada,
      '/tour': entrada,
      '/ingreso': entrada,
      '/registro': entrada,
      '/registro/pautas': entrada,
      '/registro/subida': entrada,
      '/registro/estado': entrada,
      '/identidad/mfa': entrada,
      '/identidad/contrato': entrada,
      '/identidad/bienvenida': entrada,
      '/pasanaku/unirse/ABC123': entrada,
      // La cámara del alta, en vertical (AD6).
      '/registro/camara': marco,
      '/registro/prueba-de-vida': marco,
      // Lo que no está en el inventario cae en el marco, como antes.
      '/una/ruta/nueva': marco,
      '/portadas': marco,
      '/registros': marco,
    };
    for (final MapEntry(key: camino, value: composicion) in esperado.entries) {
      test('$camino → ${composicion.name}', () {
        expect(composicionDeCamino(camino), composicion);
      });
    }
  });

  group('con menú', () {
    final pantallas = <String, Type>{
      '/pasanaku/escanear': PantallaEscanear,
      '/identidad/verificar': PantallaVerificarIdentidad,
      '/sesion/verificacion': PantallaDeEstadoDeVerificacion,
    };
    for (final MapEntry(key: ruta, value: tipo) in pantallas.entries) {
      testWidgets('$ruta a 1280: menú lateral y columna de lectura', (t) async {
        final router = await abrirEnLaWeb(t, ruta, 1280);
        expect(router.state.uri.path, ruta);
        expect(find.byType(MenuLateral), findsOneWidget);
        final ancho = t.getSize(find.byType(tipo)).width;
        expect(ancho, greaterThan(430));
        expect(ancho, lessThanOrEqualTo(720));
      });
      testWidgets('$ruta a 412: igual que hoy, sin menú', (t) async {
        await abrirEnLaWeb(t, ruta, 412);
        expect(find.byType(MenuLateral), findsNothing);
        expect(t.getSize(find.byType(tipo)).width, 412);
      });
    }
  });

  group('entrada', () {
    final pantallas = <String, Type>{
      '/portada': PantallaDePortada,
      '/tour': PantallaDeTour,
      '/ingreso': PantallaDeSesion,
      '/registro': PantallaDeRegistro,
      '/registro/pautas': PantallaDePautasDeFotos,
      '/identidad/mfa': PantallaDeMfa,
      '/identidad/contrato': PantallaDeContrato,
      '/identidad/bienvenida': PantallaDeBienvenida,
      '/pasanaku/unirse/ABC123': PantallaUnirse,
    };
    for (final MapEntry(key: ruta, value: tipo) in pantallas.entries) {
      testWidgets('$ruta a 1280: columna de entrada, sin menú ni marco', (
        t,
      ) async {
        final router = await abrirEnLaWeb(t, ruta, 1280, conSesion: false);
        expect(router.state.uri.path, ruta);
        expect(find.byType(MenuLateral), findsNothing);
        expect(find.byType(ColumnaDeEntrada), findsOneWidget);
        expect(t.getSize(find.byType(tipo)).width, anchoDeEntrada);
        expect(t.getSize(find.byType(tipo)).height, 900);
      });
      testWidgets('$ruta a 412: igual que hoy', (t) async {
        await abrirEnLaWeb(t, ruta, 412, conSesion: false);
        expect(find.byType(ColumnaDeEntrada), findsNothing);
        expect(t.getSize(find.byType(tipo)).width, 412);
      });
    }
    testWidgets('/ingreso a 768 (tablet, AD2): sigue el marco de 430', (
      t,
    ) async {
      await abrirEnLaWeb(t, '/ingreso', 768, conSesion: false);
      expect(find.byType(ColumnaDeEntrada), findsNothing);
      expect(t.getSize(find.byType(PantallaDeSesion)).width, 430);
    });
    testWidgets('/ingreso a 1280 en la app compilada (AD3): sin cambios', (
      t,
    ) async {
      t.view.physicalSize = const Size(1280, 900);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      final router = crearEnrutador(
        inicial: '/ingreso',
        sesion: await sesionAnonimaDePrueba(),
      );
      await t.pumpWidget(
        ProviderScope(
          child: MaterialApp.router(
            theme: temaDesde(Tokens.claro, Brightness.light),
            routerConfig: router,
            builder: (c, app) => comoEnLaWeb(router, app!, web: false),
          ),
        ),
      );
      await t.pumpAndSettle();
      expect(find.byType(ColumnaDeEntrada), findsNothing);
      expect(t.getSize(find.byType(PantallaDeSesion)).width, 1280);
    });
  });

  group('a11y', () {
    testWidgets(
      '/ingreso a 1280: Tab lleva el foco a un control de la columna',
      (t) async {
        await abrirEnLaWeb(t, '/ingreso', 1280, conSesion: false);
        await t.sendKeyEvent(LogicalKeyboardKey.tab);
        await t.pumpAndSettle();
        final foco = FocusManager.instance.primaryFocus;
        expect(foco, isNotNull);
        expect(foco!.context, isNotNull);
        final enLaColumna = find.ancestor(
          of: find.byWidgetPredicate((w) => identical(w, foco.context!.widget)),
          matching: find.byType(ColumnaDeEntrada),
        );
        expect(enLaColumna, findsWidgets);
        expect(foco.rect.width, greaterThan(0));
        expect(
          foco.rect.left,
          greaterThanOrEqualTo((1280 - anchoDeEntrada) / 2),
        );
        expect(foco.rect.right, lessThanOrEqualTo((1280 + anchoDeEntrada) / 2));
      },
    );
    for (final brillo in Brightness.values) {
      for (final ruta in ['/ingreso', '/portada', '/registro']) {
        testWidgets('$ruta a 1280 en ${brillo.name}: contraste AA', (t) async {
          final manija = t.ensureSemantics();
          await abrirEnLaWeb(t, ruta, 1280, conSesion: false, brillo: brillo);
          await expectLater(t, meetsGuideline(textContrastGuideline));
          manija.dispose();
        });
      }
    }
    for (final ruta in ['/pasanaku/escanear', '/identidad/verificar']) {
      testWidgets('$ruta a 1280 en dark: contraste AA con el menú', (t) async {
        final manija = t.ensureSemantics();
        await abrirEnLaWeb(t, ruta, 1280, brillo: Brightness.dark);
        await expectLater(t, meetsGuideline(textContrastGuideline));
        manija.dispose();
      });
    }
  });
}
