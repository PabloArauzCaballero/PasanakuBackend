import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:aportaya_diseno/moviles/fondo_de_marca.dart';
import 'package:aportaya_diseno/atomos/pintor_de_aura.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

void main() {
  group('CurvaDeResorte (H3.S1.M4)', () {
    const curva = Movimiento.llegaConResorte;

    test('correcto: parte en 0, termina exactamente en 1 y avanza', () {
      expect(curva.transform(0), 0);
      expect(curva.transform(1), closeTo(1, 1e-9));
      expect(curva.transform(0.25), greaterThan(0));
      expect(curva.transform(0.25), lessThan(curva.transform(0.5)));
    });

    test(
      'límite: el resorte crítico no pasa de 1 (no rebota) en toda la curva',
      () {
        for (var i = 0; i <= 100; i++) {
          expect(curva.transform(i / 100), lessThanOrEqualTo(1.0 + 1e-9));
        }
      },
    );

    test('límite: arranca más rápido que una recta (respuesta física)', () {
      expect(curva.transform(0.1), greaterThan(0.1));
    });

    test('inválido: fuera de [0,1] la curva lo rechaza en depuración', () {
      expect(() => curva.transform(1.5), throwsAssertionError);
      expect(() => curva.transform(-0.1), throwsAssertionError);
    });

    test(
      'un resorte subamortiguado sí pasa de 1 (el rebote existe y es opt-in)',
      () {
        const rebote = CurvaDeResorte(Movimiento.resorte);
        final maximo = List.generate(
          101,
          (i) => rebote.transform(i / 100),
        ).reduce((a, b) => a > b ? a : b);
        expect(maximo, greaterThan(1));
      },
    );
  });

  group('FondoDeMarca.raiz (H3.S1.M5)', () {
    for (final brillo in Brightness.values) {
      testWidgets('halo a media fuerza que el de entrada: $brillo', (
        tester,
      ) async {
        final tokens = brillo == Brightness.dark ? Tokens.oscuro : Tokens.claro;
        await tester.pumpWidget(
          conTema(
            const FondoDeMarca.raiz(hijo: SizedBox.expand()),
            brillo: brillo,
            pantallaEntera: true,
          ),
        );
        final pintor =
            tester.widget<CustomPaint>(find.byType(CustomPaint)).painter!
                as PintorDeAura;
        final base = brillo == Brightness.dark ? 0.18 : 0.09;
        expect(
          pintor.halo,
          tokens.surface.withValues(alpha: base * FondoDeMarca.intensidadRaiz),
        );
      });
    }

    testWidgets(
      'límite: intensidad 0 apaga las luces; el aura sigue sin tocar el toque',
      (tester) async {
        await tester.pumpWidget(
          conTema(
            const FondoDeMarca(intensidad: 0, hijo: SizedBox.expand()),
            pantallaEntera: true,
          ),
        );
        final pintor =
            tester.widget<CustomPaint>(find.byType(CustomPaint)).painter!
                as PintorDeAura;
        expect(pintor.halo.a, 0);
        expect(pintor.brillo.a, 0);
      },
    );

    test('inválido: una intensidad fuera de 0..1 se rechaza', () {
      expect(
        () => FondoDeMarca(intensidad: 1.5, hijo: const SizedBox()),
        throwsAssertionError,
      );
      expect(
        () => FondoDeMarca(intensidad: -1, hijo: const SizedBox()),
        throwsAssertionError,
      );
    });
  });
}
