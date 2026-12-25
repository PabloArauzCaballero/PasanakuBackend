import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

Widget _pantalla(String titulo) => Scaffold(
  body: PantallaConCabecera(
    titulo: titulo,
    cuerpo: ListView(
      children: [
        for (var i = 0; i < 40; i++)
          SizedBox(height: 50, child: Text('fila $i')),
      ],
    ),
  ),
);

Finder _caja() => find
    .descendant(
      of: find.byType(SliverPersistentHeader),
      matching: find.byType(DecoratedBox),
    )
    .first;

Finder _tituloGrande(String titulo) => find.byWidgetPredicate(
  (w) => w is Text && w.data == titulo && w.maxLines == 3,
);

void main() {
  cambioDeTemaEnCaliente();
  testWidgets('arriba el título grande; al desplazar se compacta', (t) async {
    t.view.physicalSize = const Size(360, 640);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    await t.pumpWidget(conTema(_pantalla('Título'), pantallaEntera: true));
    final alta = t.getRect(_caja()).height;

    await t.drag(find.text('fila 5'), const Offset(0, -300));
    await t.pumpAndSettle();

    expect(t.getRect(_caja()).height, lessThan(alta));
    expect(t.getRect(_caja()).height, kToolbarHeight);
  });

  testWidgets('el contenido no queda debajo de la cabecera compacta', (
    t,
  ) async {
    t.view.physicalSize = const Size(360, 640);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    await t.pumpWidget(conTema(_pantalla('Título'), pantallaEntera: true));
    final colapso = t.getRect(_caja()).height - kToolbarHeight;

    await t.drag(find.text('fila 5'), Offset(0, -(colapso + 37)));
    await t.pumpAndSettle();

    // Lo que se desplazó de más es exactamente lo que la fila 0 subió por encima
    // del borde de la cabecera: nada se esconde detrás de ella.
    expect(
      t.getRect(find.text('fila 0')).top,
      closeTo(t.getRect(_caja()).bottom - 37, 0.5),
    );
  });

  testWidgets(
    'un solo encabezado para el lector, aunque el título se vea dos veces',
    (t) async {
      final semantica = t.ensureSemantics();
      await t.pumpWidget(conTema(_pantalla('Título'), pantallaEntera: true));
      expect(find.bySemanticsLabel('Título'), findsOneWidget);
      semantica.dispose();
    },
  );

  testWidgets(
    'un título largo con letra al 200 % baja de renglón sin desbordar',
    (t) async {
      t.view.physicalSize = const Size(360, 640);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      const largo = 'Verificación pública del sorteo de tu grupo';
      await t.pumpWidget(
        conTema(_pantalla(largo), pantallaEntera: true, escala: 2),
      );
      expect(t.takeException(), isNull);
      final opacidad = t.widget<Opacity>(
        find
            .ancestor(of: _tituloGrande(largo), matching: find.byType(Opacity))
            .first,
      );
      expect(opacidad.opacity, 1);
      // Entero dentro de la cabecera: la medida del alto contempla los renglones.
      expect(
        t.getRect(_tituloGrande(largo)).bottom,
        lessThanOrEqualTo(t.getRect(_caja()).bottom),
      );
    },
  );

  testWidgets('deslizar hacia abajo sigue refrescando dentro de la cabecera', (
    t,
  ) async {
    // Mi estado y el detalle del grupo refrescan con el gesto: el `RefreshIndicator`
    // vive en el cuerpo, dentro del desplazamiento anidado de la cabecera.
    t.view.physicalSize = const Size(360, 640);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    var refrescos = 0;
    await t.pumpWidget(
      conTema(
        Scaffold(
          body: PantallaConCabecera(
            titulo: 'Título',
            cuerpo: RefreshIndicator(
              onRefresh: () async => refrescos++,
              child: ListView(
                physics: const AlwaysScrollableScrollPhysics(),
                children: [
                  for (var i = 0; i < 40; i++)
                    SizedBox(height: 50, child: Text('fila $i')),
                ],
              ),
            ),
          ),
        ),
        pantallaEntera: true,
      ),
    );
    await t.fling(find.text('fila 1'), const Offset(0, 400), 1000);
    await t.pumpAndSettle();
    expect(refrescos, 1);
  });
}

Color? _colorDeLaFranja(WidgetTester t) =>
    ((t.widget<DecoratedBox>(_caja()).decoration) as BoxDecoration).color;

void cambioDeTemaEnCaliente() {
  // R3-08: la pantalla se abre empujada sobre otra (como el detalle del grupo) y el
  // tema del sistema cambia con la app abierta. Antes la franja quedaba clara.
  for (final desplazado in [0.0, 300.0]) {
    testWidgets('la franja del título sigue al tema del sistema en caliente '
        '(desplazado $desplazado)', (t) async {
      t.view.physicalSize = const Size(360, 640);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      t.platformDispatcher.platformBrightnessTestValue = Brightness.light;
      addTearDown(t.platformDispatcher.clearPlatformBrightnessTestValue);
      final navegador = GlobalKey<NavigatorState>();
      await t.pumpWidget(
        MaterialApp(
          navigatorKey: navegador,
          theme: temaDesde(Tokens.claro, Brightness.light),
          darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
          home: const Scaffold(body: Text('inicio')),
        ),
      );
      navegador.currentState!.push(
        MaterialPageRoute<void>(builder: (_) => _pantalla('Título')),
      );
      await t.pumpAndSettle();
      if (desplazado > 0) {
        await t.drag(find.text('fila 3'), Offset(0, -desplazado));
        await t.pumpAndSettle();
      }
      expect(_colorDeLaFranja(t), Tokens.claro.bg);

      t.platformDispatcher.platformBrightnessTestValue = Brightness.dark;
      await t.pumpAndSettle();
      expect(_colorDeLaFranja(t), Tokens.oscuro.bg);
      final grande = t.widget<Text>(_tituloGrande('Título'));
      expect(grande.style!.color, Tokens.oscuro.text);

      t.platformDispatcher.platformBrightnessTestValue = Brightness.light;
      await t.pumpAndSettle();
      expect(_colorDeLaFranja(t), Tokens.claro.bg);
    });
  }

  group('conVolver', () {
    Finder volver() => find.byWidgetPredicate(
      (w) => w is BotonDeCabecera && w.etiqueta == 'Volver',
    );

    Future<void> empujar(WidgetTester t, {required bool conVolver}) async {
      await t.pumpWidget(
        conTema(
          Builder(
            builder: (context) => TextButton(
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute<void>(
                  builder: (_) => Scaffold(
                    body: PantallaConCabecera(
                      titulo: 'Subiendo',
                      conVolver: conVolver,
                      cuerpo: ListView(),
                    ),
                  ),
                ),
              ),
              child: const Text('ir'),
            ),
          ),
          pantallaEntera: true,
        ),
      );
      await t.tap(find.text('ir'));
      await t.pumpAndSettle();
    }

    testWidgets('correcto: por defecto, con pantalla anterior hay flecha', (
      t,
    ) async {
      await empujar(t, conVolver: true);
      expect(volver(), findsOneWidget);
    });

    testWidgets(
      'límite: con conVolver en falso no hay flecha aunque pueda volver',
      (t) async {
        await empujar(t, conVolver: false);
        expect(volver(), findsNothing);
        expect(find.text('Subiendo'), findsWidgets);
      },
    );

    testWidgets(
      'inválido: sin pantalla anterior y con conVolver, tampoco hay',
      (t) async {
        await t.pumpWidget(conTema(_pantalla('Solo'), pantallaEntera: true));
        expect(volver(), findsNothing);
      },
    );
  });
}
