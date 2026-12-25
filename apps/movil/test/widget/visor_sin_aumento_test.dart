import 'package:aportaya_movil/infraestructura/visor_sin_aumento.dart';
import 'package:aportaya_movil/pantallas/identidad/pasos_alta/guia_de_encuadre.dart';
import 'package:aportaya_movil/pantallas/identidad/pasos_alta/silueta_de_cara.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/juez_de_pose.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// H5 (CORR-B): «la cámara está como con mucho zoom». El visor conserva la
/// proporción del cuadro del sensor (no se estira a la de la pantalla) y las guías
/// no piden acercar el teléfono más de lo que el juez de pose necesita.
///
/// Tres niveles del contrato del visor (regla 65, el plugin es un doble acá):
/// correcto (9:16 en una pantalla más angosta), límite (misma proporción que la
/// caja; tamaño desconocido), inválido (cuadro apaisado en una caja vertical).
const _clave = Key('cuadro');

Future<Size> _tamanoDelCuadro(
  WidgetTester tester,
  Size caja,
  double proporcion,
) async {
  // La vista de prueba por omisión (800×600) recortaría la caja de 763 de alto.
  tester.view.physicalSize = const Size(1200, 1600);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(
    Directionality(
      textDirection: TextDirection.ltr,
      child: Center(
        child: SizedBox.fromSize(
          size: caja,
          // Como en las pantallas: el visor recibe el tamaño exacto de la caja.
          child: Stack(
            fit: StackFit.expand,
            children: [
              VisorSinAumento(
                proporcion: proporcion,
                child: const ColoredBox(key: _clave, color: Color(0xFF000000)),
              ),
            ],
          ),
        ),
      ),
    ),
  );
  return tester.getSize(find.byKey(_clave));
}

void main() {
  group('correcto', () {
    testWidgets('un cuadro 9:16 en un iPhone (390×763) no se estira: '
        'conserva 9:16 y ocupa todo el ancho', (tester) async {
      final t = await _tamanoDelCuadro(tester, const Size(390, 763), 9 / 16);
      expect(t.width, 390);
      expect(t.width / t.height, closeTo(9 / 16, 0.001));
      expect(t.height, lessThan(763));
    });

    test('la proporción vertical sale del tamaño apaisado del plugin', () {
      expect(proporcionVertical(const Size(1920, 1080)), closeTo(9 / 16, 1e-9));
      expect(proporcionVertical(const Size(1080, 1920)), closeTo(9 / 16, 1e-9));
    });
  });

  group('límite', () {
    testWidgets('si la caja ya tiene la proporción del cuadro, lo llena', (
      tester,
    ) async {
      final t = await _tamanoDelCuadro(tester, const Size(360, 640), 9 / 16);
      expect(t, const Size(360, 640));
    });

    test('sin tamaño informado se usa 3:4, la del sensor', () {
      expect(proporcionVertical(null), 3 / 4);
      expect(proporcionVertical(Size.zero), 3 / 4);
    });
  });

  group('inválido', () {
    testWidgets('un cuadro apaisado en una caja vertical se contiene, '
        'no se agranda ni se recorta', (tester) async {
      final t = await _tamanoDelCuadro(tester, const Size(390, 763), 16 / 9);
      expect(t.width, 390);
      expect(t.height, closeTo(390 * 9 / 16, 0.01));
    });
  });

  group('guías', () {
    const caja = Size(390, 763);

    test('sobre la cámara el carnet ocupa a lo sumo el 76 % del ancho '
        '(antes 86 %); la tarjeta del carrusel no cambia', () {
      final camara = marcoDeCarnetId1(
        caja,
        fraccion: fraccionDelCarnetEnCamara,
      );
      expect(camara.width / caja.width, lessThanOrEqualTo(0.76));
      expect(marcoDeCarnetId1(caja).width / caja.width, closeTo(0.86, 1e-9));
    });

    test('el óvalo del rostro ocupa a lo sumo el 42 % del ancho (antes 49 %) y '
        'sigue siendo más ancho que el mínimo del juez', () {
      final ovalo = const PintorDeSiluetaDeCara(
        pose: PoseDeVida.frente,
        color: Color(0xFFFFFFFF),
        velo: Color(0x88000000),
        guia: Color(0xFFFFFFFF),
        progreso: 0,
      ).contornoEn(caja).getBounds();
      final fraccion = ovalo.width / caja.width;
      expect(fraccion, lessThanOrEqualTo(0.42));
      expect(fraccion, greaterThan(JuezDePose.anchoMinimoDeFrente));
    });
  });

  group('orientación (R-B-06)', () {
    test('en vertical 9:16, en apaisado 16:9', () {
      const sensor = Size(1920, 1080);
      expect(
        proporcionSegun(sensor, Orientation.portrait),
        closeTo(9 / 16, 1e-9),
      );
      expect(
        proporcionSegun(sensor, Orientation.landscape),
        closeTo(16 / 9, 1e-9),
      );
    });

    testWidgets('con la pantalla apaisada el visor es apaisado y entero', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(844, 390);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      await tester.pumpWidget(
        const MediaQuery(
          data: MediaQueryData(size: Size(844, 390)),
          child: Directionality(
            textDirection: TextDirection.ltr,
            child: VisorDelSensor(
              tamano: Size(1920, 1080),
              child: ColoredBox(key: _clave, color: Color(0xFF000000)),
            ),
          ),
        ),
      );
      final t = tester.getSize(find.byKey(_clave));
      expect(t.width / t.height, closeTo(16 / 9, 0.001));
      expect(t.height, 390);
    });
  });
}
