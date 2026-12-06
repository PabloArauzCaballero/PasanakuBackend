import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/carrusel_de_categorias.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H1.S5.M1 · el carrusel de categorías (CU-140). Las categorías son SINTÉTICAS con las claves
/// de la semilla propuesta (A1); los íconos 3D todavía no están en el paquete (lote L4): lo
/// que se prueba acá es que el respaldo los reemplaza sin excepción.
const _categorias = <CategoriaDelCarrusel>[
  (codigo: 'ALMACEN', nombre: 'Almacén y abarrotes', iconoClave: 'almacen'),
  (codigo: 'TECNOLOGIA', nombre: 'Tecnología', iconoClave: 'tecnologia'),
  (codigo: 'HOGAR', nombre: 'Hogar', iconoClave: 'hogar'),
  (
    codigo: 'SALUD_FARMACIA',
    nombre: 'Salud y farmacia',
    iconoClave: 'salud_farmacia',
  ),
  (
    codigo: 'BELLEZA_CUIDADO',
    nombre: 'Belleza y cuidado personal',
    iconoClave: 'belleza_cuidado',
  ),
  (
    codigo: 'MODA_CALZADO',
    nombre: 'Moda y calzado',
    iconoClave: 'moda_calzado',
  ),
];

Future<List<String?>> _montar(WidgetTester t, {String? elegida}) async {
  pantallaChica(t);
  final elegidas = <String?>[];
  await t.pumpWidget(
    conTema(
      StatefulBuilder(
        builder: (context, setState) => CarruselDeCategorias(
          categorias: _categorias,
          seleccionada: elegida,
          onSeleccionar: (c) => setState(() {
            elegida = c;
            elegidas.add(c);
          }),
        ),
      ),
    ),
  );
  await t.pumpAndSettle();
  return elegidas;
}

void main() {
  testWidgets(
    'correcto: cada categoría es un botón con su nombre; elegir avisa el código',
    (t) async {
      final elegidas = await _montar(t);
      expect(find.text('Almacén y abarrotes'), findsOneWidget);
      await t.tap(find.byKey(const ValueKey('categoria-TECNOLOGIA')));
      await t.pumpAndSettle();
      expect(elegidas, ['TECNOLOGIA']);
      final nodo = t.getSemantics(find.bySemanticsLabel('Tecnología'));
      expect(
        nodo,
        matchesSemantics(
          label: 'Tecnología',
          isButton: true,
          hasTapAction: true,
          hasFocusAction: true,
          hasSelectedState: true,
          isSelected: true,
          hasEnabledState: true,
          isEnabled: true,
          isFocusable: true,
        ),
      );
    },
  );

  testWidgets('límite: tocar la elegida la quita (vuelve a todas)', (t) async {
    final elegidas = await _montar(t, elegida: 'HOGAR');
    await t.tap(find.byKey(const ValueKey('categoria-HOGAR')));
    await t.pumpAndSettle();
    expect(elegidas, [null]);
  });

  testWidgets(
    'límite: se desplaza en X para llegar a la última, sin moverse sola',
    (t) async {
      await _montar(t);
      final ultima = find.byKey(const ValueKey('categoria-MODA_CALZADO'));
      final antes = t.getTopLeft(ultima);
      await t.pump(
        const Duration(seconds: 10),
      ); // la prueba de diez segundos: nada se mueve
      expect(t.getTopLeft(ultima), antes);
      await t.drag(
        find.byType(SingleChildScrollView).last,
        const Offset(-400, 0),
      );
      await t.pumpAndSettle();
      expect(t.getTopLeft(ultima).dx, lessThan(antes.dx));
    },
  );

  testWidgets(
    'inválido: sin el ícono 3D en el paquete se ve el respaldo, sin excepción',
    (t) async {
      await _montar(t);
      expect(t.takeException(), isNull);
      expect(
        find.byIcon(IconosDeMarca.tienda),
        findsNWidgets(_categorias.length),
      );
    },
  );

  testWidgets(
    'inválido: una lista vacía no dibuja nada (ni un hueco con borde)',
    (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(
          CarruselDeCategorias(
            categorias: const [],
            seleccionada: null,
            onSeleccionar: (_) {},
          ),
        ),
      );
      expect(find.byType(InkWell), findsNothing);
    },
  );

  testWidgets(
    'accesible: objetivos de 48 dp y texto con contraste en claro y oscuro',
    (t) async {
      final asa = t.ensureSemantics();
      for (final brillo in [Brightness.light, Brightness.dark]) {
        pantallaChica(t);
        await t.pumpWidget(
          conTema(
            CarruselDeCategorias(
              categorias: _categorias,
              seleccionada: 'ALMACEN',
              onSeleccionar: (_) {},
            ),
            brillo: brillo,
          ),
        );
        await t.pumpAndSettle();
        await expectLater(t, meetsGuideline(androidTapTargetGuideline));
        await expectLater(t, meetsGuideline(labeledTapTargetGuideline));
        await expectLater(t, meetsGuideline(textContrastGuideline));
      }
      asa.dispose();
    },
  );

  testWidgets('movimiento reducido: el cambio de estado es instantáneo', (
    t,
  ) async {
    pantallaChica(t);
    t.platformDispatcher.accessibilityFeaturesTestValue =
        const FakeAccessibilityFeatures(disableAnimations: true);
    addTearDown(t.platformDispatcher.clearAccessibilityFeaturesTestValue);
    String? elegida;
    await t.pumpWidget(
      conTema(
        StatefulBuilder(
          builder: (context, setState) => CarruselDeCategorias(
            categorias: _categorias,
            seleccionada: elegida,
            onSeleccionar: (c) => setState(() => elegida = c),
          ),
        ),
      ),
    );
    await t.tap(find.byKey(const ValueKey('categoria-ALMACEN')));
    await t.pump();
    final caja = t.widget<AnimatedContainer>(
      find.descendant(
        of: find.byKey(const ValueKey('categoria-ALMACEN')),
        matching: find.byType(AnimatedContainer),
      ),
    );
    expect(caja.duration, Duration.zero);
    final borde = (caja.decoration! as BoxDecoration).border! as Border;
    expect(
      borde.top.width,
      Borde.foco,
      reason: 'ya elegida en el primer cuadro',
    );
  });
}
