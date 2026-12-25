import 'package:aportaya_diseno/moleculas/carrusel_de_categorias.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H1.S5.M1 · el carrusel en claro y oscuro, con una categoría elegida. Línea base hecha en
/// Linux (el job «App — goldens (Linux)» es el árbitro).
///
/// Los íconos 3D los agrega el lote L4. Para que este golden no cambie el día que lleguen,
/// se monta con un `AssetBundle` que NO los tiene: lo que fija es el respaldo. El ícono real
/// se mira en las capturas de L4, no acá.
class _SinIconosDeCategoria extends CachingAssetBundle {
  @override
  Future<ByteData> load(String key) {
    if (key.contains('assets/categorias/')) {
      throw FlutterError('Ícono 3D ausente a propósito: $key');
    }
    return rootBundle.load(key);
  }
}

const _categorias = <CategoriaDelCarrusel>[
  (codigo: 'ALMACEN', nombre: 'Almacén y abarrotes', iconoClave: 'almacen'),
  (codigo: 'TECNOLOGIA', nombre: 'Tecnología', iconoClave: 'tecnologia'),
  (codigo: 'HOGAR', nombre: 'Hogar', iconoClave: 'hogar'),
  (
    codigo: 'SALUD_FARMACIA',
    nombre: 'Salud y farmacia',
    iconoClave: 'salud_farmacia',
  ),
];

void main() {
  for (final (nombre, brillo) in [
    ('claro', Brightness.light),
    ('oscuro', Brightness.dark),
  ]) {
    testWidgets('carrusel de categorías · $nombre', (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        DefaultAssetBundle(
          bundle: _SinIconosDeCategoria(),
          child: conTema(
            CarruselDeCategorias(
              categorias: _categorias,
              seleccionada: 'TECNOLOGIA',
              onSeleccionar: (_) {},
            ),
            brillo: brillo,
          ),
        ),
      );
      await t.pumpAndSettle();
      await expectLater(
        find.byType(CarruselDeCategorias),
        matchesGoldenFile(
          'goldens/carrusel_de_categorias/carrusel_$nombre.png',
        ),
      );
    });
  }
}
