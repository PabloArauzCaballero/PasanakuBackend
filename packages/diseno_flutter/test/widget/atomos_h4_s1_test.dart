import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:aportaya_diseno/atomos/casilla.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/esqueleto_brillante.dart';
import 'package:aportaya_diseno/atomos/interruptor.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4.S1.M4–M7: avatar con anillo y apilados, chip con ícono por tono, esqueleto diagonal
/// que se apaga con reducir movimiento, casilla e interruptor sin `ListTile`.
void main() {
  group('ChipEstado (M5): nunca solo color', () {
    testWidgets('cada tono lleva un ícono propio y distinto', (t) async {
      final iconos = <IconData>{};
      for (final tono in Tono.values) {
        await t.pumpWidget(conTema(ChipEstado(texto: 'x', tono: tono)));
        final icono = t.widget<Icon>(find.byType(Icon)).icon!;
        iconos.add(icono);
      }
      expect(iconos.length, Tono.values.length);
    });

    testWidgets('un ícono explícito manda sobre el del tono', (t) async {
      await t.pumpWidget(
        conTema(const ChipEstado(texto: 'x', icono: Icons.add)),
      );
      expect(t.widget<Icon>(find.byType(Icon)).icon, Icons.add);
    });

    testWidgets('el lector de pantalla oye el estado con palabras', (t) async {
      await t.pumpWidget(
        conTema(const ChipEstado(texto: 'Vencido', tono: Tono.error)),
      );
      expect(find.bySemanticsLabel('Estado: Vencido'), findsOneWidget);
    });
  });

  group('Avatar (M4)', () {
    testWidgets('sin estado no dibuja anillo y mide lo pedido', (t) async {
      await t.pumpWidget(conTema(const Avatar(nombre: 'Ana Paz', tamano: 40)));
      expect(find.byType(Avatar), findsOneWidget);
      expect(t.getSize(find.byType(CircleAvatar)).width, 40);
    });

    testWidgets(
      'con estado el avatar sigue midiendo `tamano` y dice el estado',
      (t) async {
        await t.pumpWidget(
          conTema(
            const Avatar(
              nombre: 'Ana Paz',
              tamano: 40,
              estado: Tono.ok,
              descripcionDeEstado: 'al día',
            ),
          ),
        );
        expect(t.getSize(find.byType(Avatar)).width, 40);
        expect(t.getSize(find.byType(CircleAvatar)).width, lessThan(40));
        expect(find.bySemanticsLabel('Ana Paz, al día'), findsOneWidget);
      },
    );

    test(
      'un anillo sin descripción en palabras es un error de programación',
      () {
        expect(
          () => Avatar(nombre: 'Ana', estado: Tono.error),
          throwsAssertionError,
        );
      },
    );

    for (final (cuantos, esperado) in [
      (1, '1 persona: Ana Paz'),
      (3, '3 personas: Ana Paz, Beto Ruiz, Carla Soto'),
      (9, '9 personas: Ana Paz, Beto Ruiz, Carla Soto, Dani Vega y 5 más'),
    ]) {
      testWidgets('AvataresApilados con $cuantos', (t) async {
        const todos = [
          'Ana Paz',
          'Beto Ruiz',
          'Carla Soto',
          'Dani Vega',
          'Eva Luna',
          'Fito Mar',
          'Gabi Rey',
          'Hugo Sol',
          'Ines Rio',
        ];
        await t.pumpWidget(
          conTema(AvataresApilados(nombres: todos.take(cuantos).toList())),
        );
        expect(find.bySemanticsLabel(esperado), findsOneWidget);
        expect(find.byType(Avatar), findsNWidgets(cuantos > 4 ? 4 : cuantos));
        expect(find.text('+5'), cuantos == 9 ? findsOneWidget : findsNothing);
      });
    }

    testWidgets('lista vacía no ocupa lugar', (t) async {
      await t.pumpWidget(conTema(const AvataresApilados(nombres: [])));
      expect(t.getSize(find.byType(AvataresApilados)), Size.zero);
    });
  });

  group('Esqueleto (M6)', () {
    testWidgets(
      'el brillo avanza en diagonal y se apaga con reducir movimiento',
      (t) async {
        await t.pumpWidget(
          conTema(const EsqueletoBrillante(child: Esqueleto(filas: 2))),
        );
        expect(find.byType(ShaderMask), findsOneWidget);
        await t.pump(const Duration(milliseconds: 400));
        expect(t.hasRunningAnimations, isTrue);

        await t.pumpWidget(
          MediaQuery(
            data: const MediaQueryData(disableAnimations: true),
            child: conTema(
              const EsqueletoBrillante(child: Esqueleto(filas: 2)),
            ),
          ),
        );
        expect(find.byType(ShaderMask), findsNothing);
      },
    );
  });

  group('Casilla e Interruptor (M7): una sola cosa tocable, sin ListTile', () {
    testWidgets('Casilla: tocar el texto alterna y no hay ListTile', (t) async {
      var valor = false;
      await t.pumpWidget(
        conTema(
          StatefulBuilder(
            builder: (context, set) => Casilla(
              etiqueta: 'Acepto',
              detalle: 'Las reglas del grupo',
              valor: valor,
              onChanged: (v) => set(() => valor = v),
            ),
          ),
        ),
      );
      expect(find.byType(ListTile), findsNothing);
      expect(find.byType(CheckboxListTile), findsNothing);
      expect(t.getSize(find.byType(Casilla)).height, greaterThanOrEqualTo(48));
      await t.tap(find.text('Las reglas del grupo'));
      await t.pump();
      expect(valor, isTrue);
      expect(
        t.getSemantics(find.bySemanticsLabel('Acepto. Las reglas del grupo')),
        matchesSemantics(
          label: 'Acepto. Las reglas del grupo',
          hasCheckedState: true,
          isChecked: true,
          hasEnabledState: true,
          isEnabled: true,
          hasTapAction: true,
        ),
      );
    });

    testWidgets(
      'Interruptor: alterna con el toque en la fila y dice su estado',
      (t) async {
        var valor = false;
        await t.pumpWidget(
          conTema(
            StatefulBuilder(
              builder: (context, set) => Interruptor(
                etiqueta: 'Avisos',
                valor: valor,
                onChanged: (v) => set(() => valor = v),
              ),
            ),
          ),
        );
        expect(find.byType(SwitchListTile), findsNothing);
        expect(find.byType(ListTile), findsNothing);
        await t.tap(find.text('Avisos'));
        await t.pump();
        expect(valor, isTrue);
        expect(
          t.getSemantics(find.bySemanticsLabel('Avisos')),
          matchesSemantics(
            label: 'Avisos',
            hasToggledState: true,
            isToggled: true,
            hasEnabledState: true,
            isEnabled: true,
            hasTapAction: true,
          ),
        );
      },
    );

    testWidgets('deshabilitados no responden al toque', (t) async {
      await t.pumpWidget(
        conTema(
          const Column(
            children: [
              Casilla(etiqueta: 'A', valor: false, onChanged: null),
              Interruptor(etiqueta: 'B', valor: false, onChanged: null),
            ],
          ),
        ),
      );
      await t.tap(find.text('A'));
      await t.tap(find.text('B'));
      await t.pump();
      expect(t.takeException(), isNull);
    });
  });
}
