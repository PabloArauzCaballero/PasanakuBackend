import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/navegacion/escritorio/ancho_por_pagina.dart';
import 'package:aportaya_movil/navegacion/escritorio/corte.dart';
import 'package:aportaya_movil/navegacion/escritorio/destinos_de_escritorio.dart';
import 'package:aportaya_movil/navegacion/escritorio/menu_lateral.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_perfil.dart';
import 'package:aportaya_movil/pantallas/notificaciones/pantalla_de_bandeja.dart';
import 'package:flutter/material.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import '../escritorio_comun.dart';

/// H7 (CORR-D): la app elige por ancho. En el celular y en tablet, la barra inferior de
/// siempre y ningún menú; desde 1024 en la web, el menú lateral fijo y ninguna barra.
void main() {
  Future<GoRouter> montar(
    WidgetTester t,
    Size ventana, {
    bool web = true,
    String inicial = '/billetera/inicio',
  }) async {
    t.view.physicalSize = ventana;
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final router = crearEnrutador(
      inicial: inicial,
      sesion: await sesionActivaDePrueba(),
    );
    await t.pumpWidget(
      ProviderScope(
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: router,
          builder: (c, hijo) => comoEnLaWeb(router, hijo!, web: web),
        ),
      ),
    );
    await t.pumpAndSettle();
    return router;
  }

  for (final (nombre, ventana) in [
    ('celular 360', const Size(360, 800)),
    ('celular 412', const Size(412, 915)),
    ('tablet 768', const Size(768, 1024)),
    ('justo debajo del corte 1023', const Size(1023, 800)),
  ]) {
    testWidgets('$nombre: barra inferior de siempre, sin menú lateral', (
      t,
    ) async {
      await montar(t, ventana);
      expect(find.byType(BarraPestanas), findsOneWidget);
      expect(find.byType(MenuLateral), findsNothing);
    });
  }

  for (final (nombre, ventana) in [
    ('escritorio 1024', const Size(1024, 768)),
    ('escritorio 1280', const Size(1280, 800)),
    ('escritorio 1440', const Size(1440, 900)),
  ]) {
    testWidgets('$nombre: menú lateral fijo, sin barra inferior', (t) async {
      await montar(t, ventana);
      expect(find.byType(MenuLateral), findsOneWidget);
      expect(find.byType(BarraPestanas), findsNothing);
      expect(t.getSize(find.byType(MenuLateral)).width, anchoDelMenuLateral);
    });
  }

  testWidgets('la app compilada (no web) a 1280 sigue con la barra (AD3)', (
    t,
  ) async {
    await montar(t, const Size(1280, 800), web: false);
    expect(find.byType(BarraPestanas), findsOneWidget);
    expect(find.byType(MenuLateral), findsNothing);
  });

  testWidgets('el menú navega y enciende la entrada', (t) async {
    final router = await montar(t, const Size(1440, 900));
    await t.tap(find.text('Mis grupos'));
    await t.pumpAndSettle();
    expect(router.state.uri.toString(), '/pasanaku/mi-estado');
    await t.tap(find.text('Perfil'));
    await t.pumpAndSettle();
    expect(router.state.uri.toString(), '/identidad/perfil');
    expect(find.byType(MenuLateral), findsOneWidget);
  });

  testWidgets(
    'R-D-01/02: el lector de pantalla ve cada entrada y el logo, con tap',
    (t) async {
      final semantica = t.ensureSemantics();
      await montar(t, const Size(1280, 800));
      for (final s in seccionesDelMenu) {
        for (final d in s.destinos) {
          final nodo = t.getSemantics(find.bySemanticsLabel(d.texto).first);
          expect(
            nodo.getSemanticsData().hasAction(SemanticsAction.tap),
            isTrue,
            reason: '${d.texto} sin tap para el lector',
          );
        }
      }
      final logo = t.getSemantics(
        find.bySemanticsLabel('AportaYa, volver a la billetera'),
      );
      expect(logo.getSemanticsData().hasAction(SemanticsAction.tap), isTrue);
      semantica.dispose();
    },
  );

  testWidgets('R-D-04: el foco va primero al menú y después al contenido', (
    t,
  ) async {
    await montar(t, const Size(1280, 800));
    final menu = find.byType(MenuLateral);
    bool enElMenu() {
      final c = FocusManager.instance.primaryFocus?.context;
      return c != null &&
          find
              .descendant(of: menu, matching: find.byWidget(c.widget))
              .evaluate()
              .isNotEmpty;
    }

    final entradas = [for (final s in seccionesDelMenu) ...s.destinos].length;
    // Logo + cada entrada: todo dentro del menú.
    for (var i = 0; i < entradas + 1; i++) {
      await t.sendKeyEvent(LogicalKeyboardKey.tab);
      await t.pump();
      expect(enElMenu(), isTrue, reason: 'Tab ${i + 1} fuera del menú');
    }
    // El siguiente sale del menú hacia el contenido.
    await t.sendKeyEvent(LogicalKeyboardKey.tab);
    await t.pump();
    expect(enElMenu(), isFalse);
    expect(FocusManager.instance.primaryFocus, isNotNull);
  });

  testWidgets(
    'R-D-05: al apilar una pantalla, la de abajo no cambia de ancho',
    (t) async {
      final router = await montar(t, const Size(1280, 800));
      final antes = t.getSize(find.byType(PantallaDeSaldo)).width;
      expect(antes, greaterThan(anchoDeLectura));
      router.push('/billetera/recargar');
      await t.pump();
      await t.pump(const Duration(milliseconds: 100));
      expect(
        t.getSize(find.byType(PantallaDeSaldo, skipOffstage: false)).width,
        antes,
      );
      await t.pumpAndSettle();
      router.pop();
      await t.pump();
      await t.pump(const Duration(milliseconds: 100));
      expect(t.getSize(find.byType(PantallaDeSaldo)).width, antes);
      await t.pumpAndSettle();
    },
  );

  testWidgets(
    'R-D-06: la campana conserva el menú y va en columna de lectura',
    (t) async {
      final router = await montar(t, const Size(1280, 800));
      router.push('/notificaciones/bandeja');
      await t.pumpAndSettle();
      expect(find.byType(MenuLateral), findsOneWidget);
      final ancho = t.getSize(find.byType(PantallaDeBandeja)).width;
      expect(ancho, greaterThan(430));
      expect(ancho, lessThanOrEqualTo(anchoDeLectura));
    },
  );

  testWidgets('el perfil va en columna de lectura, no estirado a 1440', (
    t,
  ) async {
    await montar(t, const Size(1440, 900), inicial: '/identidad/perfil');
    expect(
      t.getSize(find.byType(PantallaDePerfil)).width,
      lessThanOrEqualTo(anchoDeLectura),
    );
  });

  test('anchoParaPagina: columnas para billetera, grupos y un grupo', () {
    double? a(String? nombre, [Map<String, String> args = const {}]) =>
        anchoParaPagina(RouteSettings(name: nombre, arguments: args));
    expect(a(null), isNull, reason: 'la página del shell no lleva tope');
    expect(a('billetera.inicio'), anchoAmplio);
    expect(a('pasanaku.miEstado'), anchoAmplio);
    expect(a('pasanaku.grupo', {'grupoId': 'g1'}), anchoAmplio);
    expect(a('pasanaku.crearGrupo'), anchoDeLectura);
    expect(a('pasanaku.cobrar', {'grupoId': 'g1'}), anchoDeLectura);
    expect(a('pasanaku.aportar'), anchoDeLectura);
    expect(a('pasanaku.miEstado', {'participante': 'p'}), anchoDeLectura);
    expect(a('billetera.extracto'), anchoDeLectura);
    expect(a('/identidad/perfil'), anchoDeLectura);
  });
}
