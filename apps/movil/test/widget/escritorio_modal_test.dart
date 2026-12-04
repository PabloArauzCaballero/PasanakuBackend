import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/navegacion/escritorio/entrada_del_menu.dart';
import 'package:aportaya_movil/navegacion/escritorio/menu_lateral.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:flutter/material.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import '../escritorio_comun.dart';

/// R-D-15 (REV-D, pasada 2): con un diálogo u hoja modal abiertos, el menú lateral de
/// escritorio queda detrás de la barrera: no se toca, Tab no sale del modal y el lector no
/// lo ve. R-D-16: en la bandeja sigue encendida la entrada de abajo.
void main() {
  Future<GoRouter> montar(WidgetTester t, String inicial) async {
    t.view.physicalSize = const Size(1280, 800);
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
          builder: (c, app) => comoEnLaWeb(router, app!),
        ),
      ),
    );
    await t.pumpAndSettle();
    return router;
  }

  List<String> etiquetas(WidgetTester t) {
    final salida = <String>[];
    void visitar(SemanticsNode n) {
      salida.add(n.label);
      n.visitChildren((h) {
        visitar(h);
        return true;
      });
    }

    visitar(
      t.binding.renderViews.first.owner!.semanticsOwner!.rootSemanticsNode!,
    );
    return salida;
  }

  bool focoEnElMenu(WidgetTester t) {
    final c = FocusManager.instance.primaryFocus?.context;
    return c != null &&
        find
            .descendant(
              of: find.byType(MenuLateral),
              matching: find.byWidget(c.widget),
            )
            .evaluate()
            .isNotEmpty;
  }

  for (final (nombre, abrir) in <(String, Future<void> Function(BuildContext))>[
    (
      'hoja modal',
      (c) => showModalBottomSheet<void>(
        context: c,
        builder: (_) => Padding(
          padding: const EdgeInsets.all(16),
          child: TextButton(onPressed: () {}, child: const Text('En la hoja')),
        ),
      ),
    ),
    (
      'diálogo',
      (c) => showDialog<void>(
        context: c,
        builder: (_) => AlertDialog(
          content: TextButton(
            onPressed: () {},
            child: const Text('En el diálogo'),
          ),
        ),
      ),
    ),
  ]) {
    testWidgets('$nombre abierto: el menú no se toca, no toma foco ni se lee', (
      t,
    ) async {
      final semantica = t.ensureSemantics();
      final router = await montar(t, '/billetera/inicio');
      abrir(t.element(find.byType(PantallaDeSaldo))).ignore();
      await t.pumpAndSettle();

      // Clic en el menú: no navega por debajo del modal.
      await t.tap(find.text('Mis grupos'), warnIfMissed: false);
      await t.pumpAndSettle();
      expect(router.state.uri.toString(), '/billetera/inicio');

      // El lector no ve el menú (se recorre el árbol semántico real).
      expect(etiquetas(t), isNot(contains('Mis grupos')));

      // Tab no sale del modal hacia el menú.
      for (var i = 0; i < 6; i++) {
        await t.sendKeyEvent(LogicalKeyboardKey.tab);
        await t.pump();
        expect(focoEnElMenu(t), isFalse, reason: 'Tab ${i + 1} en el menú');
      }

      // Al cerrarlo, el menú vuelve.
      await t.sendKeyEvent(LogicalKeyboardKey.escape);
      await t.pumpAndSettle();
      expect(etiquetas(t), contains('Mis grupos'));
      await t.tap(find.text('Mis grupos'));
      await t.pumpAndSettle();
      expect(router.state.uri.toString(), '/pasanaku/mi-estado');
      semantica.dispose();
    });
  }

  testWidgets('R-D-16: en la bandeja sigue encendida la entrada de abajo', (
    t,
  ) async {
    final router = await montar(t, '/pasanaku/mi-estado');
    router.push('/notificaciones/bandeja');
    await t.pumpAndSettle();
    final entrada = t.widget<EntradaDelMenu>(
      find.widgetWithText(EntradaDelMenu, 'Mis grupos'),
    );
    expect(entrada.activa, isTrue);
  });

  /// R-D-19: el menú se apaga solo por una hoja viva y a la vista.
  Future<void> abrirHoja(WidgetTester t) async {
    showModalBottomSheet<void>(
      context: t.element(find.byType(PantallaDeSaldo)),
      builder: (_) => const SizedBox(height: 120, child: Text('Hoja')),
    ).ignore();
    await t.pumpAndSettle();
    expect(etiquetas(t), isNot(contains('Perfil')), reason: 'apagado');
  }

  Future<void> menuFunciona(WidgetTester t, GoRouter router) async {
    expect(etiquetas(t), contains('Perfil'));
    await t.tap(find.text('Perfil'));
    await t.pumpAndSettle();
    expect(router.state.uri.toString(), '/identidad/perfil');
  }

  testWidgets(
    'R-D-19.1: hoja abierta y la URL va a otra rama: el menú funciona',
    (t) async {
      final semantica = t.ensureSemantics();
      final router = await montar(t, '/billetera/inicio');
      await abrirHoja(t);
      router.go('/pasanaku/mi-estado');
      await t.pumpAndSettle();
      await menuFunciona(t, router);
      semantica.dispose();
    },
  );

  testWidgets(
    'R-D-19.2: hoja abierta, salir del shell y volver: el menú funciona',
    (t) async {
      final semantica = t.ensureSemantics();
      final router = await montar(t, '/billetera/inicio');
      await abrirHoja(t);
      router.go('/identidad/contrato');
      await t.pumpAndSettle();
      expect(find.byType(MenuLateral), findsNothing);
      router.go('/billetera/inicio');
      await t.pumpAndSettle();
      await menuFunciona(t, router);
      semantica.dispose();
    },
  );

  testWidgets(
    'R-D-19.3: hoja en la rama A, ir a B y volver a A: en B el menú anda; en A la hoja '
    'sigue abierta (la rama conserva su pila) y el menú vuelve a quedar detrás',
    (t) async {
      final semantica = t.ensureSemantics();
      final router = await montar(t, '/billetera/inicio');
      await abrirHoja(t);
      router.go('/pasanaku/mi-estado');
      await t.pumpAndSettle();
      expect(etiquetas(t), contains('Perfil'));
      router.go('/billetera/inicio');
      await t.pumpAndSettle();
      expect(find.text('Hoja'), findsOneWidget);
      expect(etiquetas(t), isNot(contains('Perfil')));
      await t.tap(find.text('Perfil'), warnIfMissed: false);
      await t.pumpAndSettle();
      expect(router.state.uri.toString(), '/billetera/inicio');
      semantica.dispose();
    },
  );
}
