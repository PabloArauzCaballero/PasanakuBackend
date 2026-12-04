import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// **Cada pestaña abre su pantalla, no la primera ruta que encuentra.**
///
/// `StatefulShellBranch` arranca en la primera ruta declarada de la rama si no se le
/// dice otra cosa. Para `identidad` esa primera ruta es `/identidad`, que es **iniciar
/// sesión**: tocar «Perfil» dejaba a alguien ya identificado frente a un formulario de
/// login, sin saber por qué. Cada rama declara su casa, y esto lo vigila.
void main() {
  Widget appCon(GoRouter router) => ProviderScope(
    child: MaterialApp.router(
      theme: temaDesde(Tokens.claro, Brightness.light),
      routerConfig: router,
    ),
  );

  testWidgets('«Perfil» abre el perfil, nunca la pantalla de iniciar sesión', (
    tester,
  ) async {
    final router = crearEnrutador(
      inicial: '/billetera/inicio',
      sesion: await sesionActivaDePrueba(),
    );
    await tester.pumpWidget(appCon(router));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Perfil'));
    await tester.pumpAndSettle();

    expect(router.state.uri.toString(), '/identidad/perfil');
    expect(
      router.state.uri.toString(),
      isNot('/identidad'),
      reason: 'esa es la pantalla de iniciar sesión',
    );
  });

  testWidgets(
    '«Grupos» abre el estado de los pasanakus, no el marcador vacío',
    (tester) async {
      final router = crearEnrutador(
        inicial: '/billetera/inicio',
        sesion: await sesionActivaDePrueba(),
      );
      await tester.pumpWidget(appCon(router));
      await tester.pumpAndSettle();

      await tester.tap(find.text('Grupos'));
      await tester.pumpAndSettle();

      expect(router.state.uri.toString(), '/pasanaku/mi-estado');
    },
  );

  // REV-C R-C-09: «Movimientos» cedió su pestaña a «Tienda» (el QR no entraba en el medio con
  // cinco destinos de 48 px a 320). El extracto sigue en la rama de la billetera y se llega
  // desde Inicio («Movimientos · Ver extracto»); estando ahí, la barra enciende Inicio.
  testWidgets(
    'el extracto comparte rama con Inicio: lo enciende y desde ahí se vuelve a Inicio',
    (tester) async {
      final router = crearEnrutador(
        inicial: '/billetera/extracto',
        sesion: await sesionActivaDePrueba(),
      );
      await tester.pumpWidget(appCon(router));
      await tester.pumpAndSettle();

      final barra = tester.widget<BarraPestanas>(find.byType(BarraPestanas));
      expect(barra.destinos[barra.actual].texto, 'Inicio');
      expect(
        find.text('Movimientos'),
        findsNothing,
        reason: 'ya no es pestaña',
      );

      await tester.tap(find.text('Inicio'));
      await tester.pumpAndSettle();
      expect(router.state.uri.toString(), '/billetera/inicio');
    },
  );

  testWidgets(
    '«Tienda» desde otra pestaña abre la tienda, no la casa de otra rama (H6.S4.M8)',
    (tester) async {
      final router = crearEnrutador(
        inicial: '/billetera/inicio',
        sesion: await sesionActivaDePrueba(),
      );
      await tester.pumpWidget(appCon(router));
      await tester.pumpAndSettle();

      await tester.tap(find.text('Grupos'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Tienda'));
      await tester.pumpAndSettle();
      expect(router.state.uri.toString(), '/alianzas/tienda');
    },
  );

  testWidgets(
    'Ayuda dejó la barra (A6) y se llega desde el perfil, con «Perfil» encendido',
    (tester) async {
      // Un teléfono, no los 800×600 de fábrica: el botón del medio de la barra sobresale 12 dp
      // sobre el cuerpo y a ese tamaño la fila quedaba justo debajo de él.
      tester.view.physicalSize = const Size(1080, 2280);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final router = crearEnrutador(
        inicial: '/billetera/inicio',
        sesion: await sesionActivaDePrueba(),
      );
      await tester.pumpWidget(appCon(router));
      await tester.pumpAndSettle();
      expect(
        find.descendant(
          of: find.byType(BarraPestanas),
          matching: find.text('Ayuda'),
        ),
        findsNothing,
      );

      await tester.tap(find.text('Perfil'));
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.text('Ayuda'));
      await tester.tap(find.text('Ayuda'));
      await tester.pumpAndSettle();
      expect(router.state.uri.toString(), '/soporte/ayuda');
      final barra = tester.widget<BarraPestanas>(find.byType(BarraPestanas));
      // Inicio · Grupos · [QR] · Tienda · Perfil (REV-C R-C-09): Perfil es el cuarto destino.
      expect(barra.actual, 3, reason: 'Perfil, de donde cuelga Ayuda');
      expect(barra.destinos[barra.actual].texto, 'Perfil');
    },
  );

  /// **Las pantallas de antes de tener sesión no llevan barra de pestañas.**
  ///
  /// El contrato de adhesión es el octavo paso de crear una cuenta, y vivía dentro del
  /// shell: se leía con «Inicio · Grupos · Movimientos · Perfil» debajo y «Perfil»
  /// encendido, como si ya hubiera una sesión y un perfil que mirar. Lo mismo la
  /// bienvenida, que se ve cuando la cuenta recién se pidió.
  for (final ruta in [
    '/portada',
    '/tour',
    '/ingreso',
    '/registro',
    '/identidad/contrato',
    '/identidad/bienvenida',
    '/identidad/mfa',
  ]) {
    testWidgets('$ruta se ve sin la barra de pestañas', (tester) async {
      // Un teléfono de verdad, no los 800×600 de fábrica del entorno de pruebas:
      // estas pantallas se maquetan para un celular y medirlas en una ventana que no
      // existe reporta desbordes que nadie ve nunca.
      tester.view.physicalSize = const Size(1290, 2796);
      tester.view.devicePixelRatio = 3;
      addTearDown(tester.view.reset);
      final router = crearEnrutador(
        inicial: ruta,
        sesion: await sesionAnonimaDePrueba(),
      );
      await tester.pumpWidget(appCon(router));
      await tester.pumpAndSettle();

      expect(
        find.byType(BarraPestanas),
        findsNothing,
        reason:
            'ahí todavía no hay sesión: la barra ofrece destinos que no existen',
      );
    });
  }
}
