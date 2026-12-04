import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/navegacion/escritorio/corte.dart';
import 'package:aportaya_movil/navegacion/escritorio/menu_lateral.dart';
import 'package:aportaya_movil/navegacion/escritorio/shell_de_escritorio.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_perfil.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// H7 (CORR-D): el shell elige por ancho. En el celular y en tablet, la barra inferior de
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
          builder: (c, hijo) =>
              EscritorioHabilitado(habilitado: web, child: hijo!),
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
      expect(find.byType(ShellDeEscritorio), findsNothing);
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

  testWidgets('el menú navega dentro del shell y enciende la entrada', (
    t,
  ) async {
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
    'el perfil va en columna de lectura, no estirado a 1440 (H3.S1.M5)',
    (t) async {
      await montar(t, const Size(1440, 900), inicial: '/identidad/perfil');
      expect(
        t.getSize(find.byType(PantallaDePerfil)).width,
        lessThanOrEqualTo(anchoDeLectura),
      );
    },
  );

  test(
    'anchoParaRuta: columnas para billetera, grupos y un grupo; lectura el resto',
    () {
      expect(anchoParaRuta('/billetera/inicio'), anchoAmplio);
      expect(anchoParaRuta('/pasanaku/mi-estado'), anchoAmplio);
      expect(anchoParaRuta('/pasanaku/grupos/g1'), anchoAmplio);
      expect(anchoParaRuta('/pasanaku/grupos/nuevo'), anchoDeLectura);
      expect(anchoParaRuta('/pasanaku/grupos/g1/cobrar'), anchoDeLectura);
      expect(
        anchoParaRuta('/pasanaku/obligaciones/o1/aportar'),
        anchoDeLectura,
      );
      expect(
        anchoParaRuta('/pasanaku/mi-estado?participante=p&usuario=u'),
        anchoDeLectura,
      );
      expect(anchoParaRuta('/identidad/perfil'), anchoDeLectura);
      expect(anchoParaRuta('/billetera/extracto'), anchoDeLectura);
    },
  );
}
