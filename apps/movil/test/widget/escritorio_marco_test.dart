import 'package:aportaya_diseno/moviles/como_en_un_telefono.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/navegacion/escritorio/shell_a_la_vista.dart';
import 'package:aportaya_movil/navegacion/escritorio/menu_lateral.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../escritorio_comun.dart';

/// H7 (CORR-D): en la web, el marco «como en un teléfono» se retira solo desde 1024 px y
/// solo si lo que está a la vista tiene versión de escritorio. Lo demás queda como hoy.
void main() {
  Future<double> anchoAdentro(
    WidgetTester t,
    Size ventana, {
    bool? sinMarco,
    bool esWeb = true,
  }) async {
    t.view.physicalSize = ventana;
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    late double ancho;
    await t.pumpWidget(
      MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: ComoEnUnTelefono(
          esWeb: esWeb,
          sinMarco: sinMarco == null ? null : () => sinMarco,
          child: Builder(
            builder: (c) {
              ancho = MediaQuery.sizeOf(c).width;
              return const SizedBox.expand();
            },
          ),
        ),
      ),
    );
    return ancho;
  }

  testWidgets(
    'web a 1280 con pantalla de escritorio: sin marco, ventana entera',
    (t) async {
      expect(
        await anchoAdentro(t, const Size(1280, 800), sinMarco: true),
        1280,
      );
    },
  );

  testWidgets(
    'web a 1280 con pantalla sin versión de escritorio: marco de 430',
    (t) async {
      expect(
        await anchoAdentro(t, const Size(1280, 800), sinMarco: false),
        430,
      );
    },
  );

  testWidgets(
    'web a 768 (tablet): el marco sigue aunque haya versión de escritorio',
    (t) async {
      expect(await anchoAdentro(t, const Size(768, 1024), sinMarco: true), 430);
    },
  );

  testWidgets('sin la pregunta (uso anterior): siempre el marco en web ancha', (
    t,
  ) async {
    expect(await anchoAdentro(t, const Size(1440, 900)), 430);
  });

  testWidgets('la app compilada nunca lleva marco', (t) async {
    expect(
      await anchoAdentro(
        t,
        const Size(1280, 800),
        sinMarco: false,
        esWeb: false,
      ),
      1280,
    );
  });

  testWidgets(
    'shellALaVista: pestañas sí; una ruta de arriba apilada encima, no',
    (t) async {
      final router = crearEnrutador(
        inicial: '/billetera/inicio',
        sesion: await sesionActivaDePrueba(),
      );
      await t.pumpWidget(
        ProviderScope(
          child: MaterialApp.router(
            theme: temaDesde(Tokens.claro, Brightness.light),
            routerConfig: router,
          ),
        ),
      );
      await t.pumpAndSettle();
      expect(shellALaVista(router), isTrue);

      // Dentro de una rama (pila propia del shell) sigue siendo el shell.
      router.push('/billetera/extracto');
      await t.pumpAndSettle();
      expect(shellALaVista(router), isTrue);

      // Los avisos se apilan por encima del shell: vuelven al marco.
      router.push('/notificaciones/bandeja');
      await t.pumpAndSettle();
      expect(shellALaVista(router), isFalse);

      router.pop();
      await t.pumpAndSettle();
      expect(shellALaVista(router), isTrue);
    },
  );

  testWidgets(
    'con el enrutador real: avisos con menú; el alta en columna; sin romper el cuadro',
    (t) async {
      t.view.physicalSize = const Size(1280, 800);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      final router = crearEnrutador(
        inicial: '/billetera/inicio',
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
      expect(t.takeException(), isNull);
      expect(rutaConEscritorio(router), isTrue);
      expect(t.getSize(find.byType(PantallaDeSaldo)).width, greaterThan(430));

      router.push('/notificaciones/bandeja');
      await t.pumpAndSettle();
      expect(t.takeException(), isNull);
      expect(shellALaVista(router), isFalse);
      expect(rutaConEscritorio(router), isTrue);
      expect(find.byType(MenuLateral), findsOneWidget);

      router.pop();
      await t.pumpAndSettle();
      expect(t.takeException(), isNull);

      // CORR-D2: el alta (contrato) sale del marco a la columna de entrada, sin menú.
      router.go('/identidad/contrato');
      await t.pumpAndSettle();
      expect(composicionDe(router), ComposicionDeEscritorio.entrada);
      expect(rutaConEscritorio(router), isTrue);
      expect(find.byType(MenuLateral), findsNothing);
    },
  );
}
