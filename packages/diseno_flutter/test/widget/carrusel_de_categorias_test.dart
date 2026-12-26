import 'package:aportaya_diseno/atomos/icono_de_categoria.dart';
import 'package:aportaya_diseno/moleculas/carrusel_de_categorias.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H1.S5.M1 · el carrusel de categorías (CU-140). Las categorías son SINTÉTICAS con las claves
/// de la semilla propuesta (A1). Los íconos 3D ya viajan en el paquete (lote L4), así que la
/// ausencia del archivo se FUERZA con un bundle de prueba: lo que se prueba es que el respaldo
/// los reemplaza sin excepción, y que con el asset presente se ve el ícono 3D.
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

/// Un bundle que se comporta como el real salvo que NO tiene los íconos 3D de categoría:
/// pedirlos falla igual que si el archivo faltara en el paquete.
class _BundleSinIconosDeCategoria extends CachingAssetBundle {
  static bool _esIcono(String clave) => clave.contains('assets/categorias/');

  @override
  Future<ByteData> load(String key) {
    if (_esIcono(key)) {
      return Future<ByteData>.error(FlutterError('Asset no encontrado: $key'));
    }
    return rootBundle.load(key);
  }
}

Future<List<String?>> _montar(
  WidgetTester t, {
  String? elegida,
  AssetBundle? bundle,
}) async {
  pantallaChica(t);
  final elegidas = <String?>[];
  Widget carrusel = StatefulBuilder(
    builder: (context, setState) => CarruselDeCategorias(
      categorias: _categorias,
      seleccionada: elegida,
      onSeleccionar: (c) => setState(() {
        elegida = c;
        elegidas.add(c);
      }),
    ),
  );
  if (bundle != null) {
    carrusel = DefaultAssetBundle(bundle: bundle, child: carrusel);
  }
  await t.pumpWidget(conTema(carrusel));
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
      await t.runAsync(() async {
        await _montar(t, bundle: _BundleSinIconosDeCategoria());
        // La carga de imágenes falla fuera del reloj falso: se le da tiempo real.
        await Future<void>.delayed(const Duration(milliseconds: 200));
      });
      await t.pumpAndSettle();
      expect(t.takeException(), isNull);
      for (final c in _categorias) {
        expect(find.byIcon(iconoDeCategoria(c.codigo)), findsOneWidget);
      }
    },
  );

  testWidgets(
    'correcto: con el ícono 3D en el paquete se ve el 3D y no el respaldo',
    (t) async {
      await t.runAsync(() async {
        await _montar(t);
        await Future<void>.delayed(const Duration(milliseconds: 200));
      });
      await t.pumpAndSettle();
      expect(t.takeException(), isNull);
      for (final c in _categorias) {
        expect(find.byIcon(iconoDeCategoria(c.codigo)), findsNothing);
      }
      final imagenes = t.widgetList<Image>(find.byType(Image)).toList();
      expect(imagenes, hasLength(_categorias.length));
      for (final (i, imagen) in imagenes.indexed) {
        final proveedor = imagen.image as AssetImage;
        expect(
          proveedor.assetName,
          CarruselDeCategorias.rutaDelIcono(_categorias[i].iconoClave),
        );
        expect(proveedor.package, 'aportaya_diseno');
      }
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

  testWidgets(
    'límite: con la letra al doble cada nombre tiene el doble de lugar',
    (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(
          CarruselDeCategorias(
            categorias: _categorias,
            seleccionada: null,
            onSeleccionar: (_) {},
          ),
          escala: 2,
        ),
      );
      await t.pumpAndSettle();
      // La fuente de prueba es más ancha que la real: se mide el lugar, que crece igual que la
      // letra. Que el nombre no se parta se mira en la captura al 200 %.
      expect(
        t.getSize(find.byKey(const ValueKey('categoria-TECNOLOGIA'))).width,
        CarruselDeCategorias.anchoDelBoton * 2,
      );
      expect(t.takeException(), isNull);
    },
  );
}
