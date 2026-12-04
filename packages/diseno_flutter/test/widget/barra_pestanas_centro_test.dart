import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// REV-C R-C-02: el botón del medio está en el centro de la barra con 4 y con 5 destinos
/// (la Tienda de CORR-C hizo cinco). Antes, con 5, se corría 24–32 px a la derecha.
({String texto, IconData icono, IconData iconoActivo, int novedades}) _d(
  String texto,
) => (
  texto: texto,
  icono: Icons.circle,
  iconoActivo: Icons.circle,
  novedades: 0,
);

Future<void> _montar(
  WidgetTester tester,
  double ancho,
  List<String> textos, {
  int actual = 0,
}) async {
  tester.view.physicalSize = Size(ancho, 800);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(
    conTema(
      Scaffold(
        bottomNavigationBar: BarraPestanas(
          destinos: [for (final t in textos) _d(t)],
          actual: actual,
          onChanged: (_) {},
          central: (
            icono: Icons.qr_code,
            etiqueta: 'Escanear invitación',
            alTocar: () {},
          ),
        ),
      ),
      pantallaEntera: true,
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  const cuatro = ['Inicio', 'Grupos', 'Movimientos', 'Perfil'];
  const cinco = ['Inicio', 'Grupos', 'Tienda', 'Movimientos', 'Perfil'];

  for (final ancho in [320.0, 360.0, 412.0]) {
    for (final textos in [cuatro, cinco]) {
      testWidgets('${textos.length} destinos a $ancho px: el QR en el centro', (
        tester,
      ) async {
        await _montar(tester, ancho, textos);
        final barra = tester.getRect(find.byType(BarraPestanas));
        final qr = tester.getRect(find.byKey(const ValueKey('accion-central')));
        expect((qr.center.dx - barra.center.dx).abs(), lessThan(0.5));
      });
    }
  }

  testWidgets('con 4 destinos las columnas siguen siendo iguales', (
    tester,
  ) async {
    await _montar(tester, 360, cuatro);
    final anchos = [
      for (final t in cuatro)
        tester.getSize(find.byKey(ValueKey('destino-$t'))).width,
    ];
    for (final a in anchos) {
      expect(a, closeTo(anchos.first, 0.5));
    }
  });

  testWidgets('con 5 destinos las dos mitades miden lo mismo', (tester) async {
    await _montar(tester, 360, cinco);
    double ancho(String t) =>
        tester.getSize(find.byKey(ValueKey('destino-$t'))).width;
    final izquierda = ancho('Inicio') + ancho('Grupos') + ancho('Tienda');
    final derecha = ancho('Movimientos') + ancho('Perfil');
    expect(izquierda, closeTo(derecha, 0.5));
  });

  test('la píldora se centra en el casillero de cada destino', () {
    final pesos = pesosDeCasilleros(5, conCentral: true);
    expect(pesos, [10, 10, 10, 12, 15, 15]);
    // Casillero 3 = el QR, en la mitad exacta.
    expect(centroDeCasillero(3, pesos, 720), closeTo(360, 1e-9));
    // A mitad de camino entre dos casilleros, a mitad de camino entre sus centros.
    final medio = centroDeCasillero(0.5, pesos, 720);
    expect(
      medio,
      closeTo(
        (centroDeCasillero(0, pesos, 720) + centroDeCasillero(1, pesos, 720)) /
            2,
        1e-9,
      ),
    );
    expect(pesosDeCasilleros(4, conCentral: true).toSet().length, 1);
  });
}
