import 'package:aportaya_diseno/moleculas/checklist_de_activacion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

List<PasoDeActivacion> _pasos(int hechos, {List<String>? tocados}) => [
  for (final (i, texto) in [
    'Verificá tu identidad',
    'Sumate a tu primer grupo',
    'Hacé tu primera recarga',
  ].indexed)
    (texto: texto, completo: i < hechos, alTocar: () => tocados?.add(texto)),
];

Widget _montar(
  List<PasoDeActivacion> pasos, {
  Brightness b = Brightness.light,
}) => conTema(ChecklistDeActivacion(pasos: pasos), brillo: b);

void main() {
  group('ChecklistDeActivacion (H7.S2.M1)', () {
    testWidgets(
      'correcto: con un paso hecho muestra 1 de 3 y los tres textos',
      (t) async {
        await t.pumpWidget(_montar(_pasos(1)));
        await t.pumpAndSettle();
        expect(find.text('1 de 3 listos'), findsOneWidget);
        expect(find.text('Verificá tu identidad'), findsOneWidget);
        expect(find.text('Hacé tu primera recarga'), findsOneWidget);
      },
    );

    testWidgets('correcto: tocar un paso pendiente avisa cuál', (t) async {
      final tocados = <String>[];
      await t.pumpWidget(_montar(_pasos(1, tocados: tocados)));
      await t.tap(find.text('Sumate a tu primer grupo'));
      expect(tocados, ['Sumate a tu primer grupo']);
    });

    testWidgets('correcto: el estado se dice con palabras, no solo con color', (
      t,
    ) async {
      final semantica = t.ensureSemantics();
      await t.pumpWidget(_montar(_pasos(1)));
      expect(find.bySemanticsLabel('Verificá tu identidad, hecho'), findsOne);
      expect(
        find.bySemanticsLabel('Sumate a tu primer grupo, pendiente'),
        findsOne,
      );
      semantica.dispose();
    });

    testWidgets('límite: con todos los pasos hechos se oculta', (t) async {
      await t.pumpWidget(_montar(_pasos(3)));
      expect(find.byType(Text), findsNothing);
    });

    testWidgets('límite: un paso hecho no responde al toque', (t) async {
      final tocados = <String>[];
      await t.pumpWidget(_montar(_pasos(1, tocados: tocados)));
      await t.tap(find.text('Verificá tu identidad'));
      expect(tocados, isEmpty);
    });

    testWidgets('límite: cada fila toca 48 dp o más, también en oscuro', (
      t,
    ) async {
      await t.pumpWidget(_montar(_pasos(0), b: Brightness.dark));
      for (final texto in [
        'Verificá tu identidad',
        'Hacé tu primera recarga',
      ]) {
        final fila = find.ancestor(
          of: find.text(texto),
          matching: find.byType(InkWell),
        );
        expect(t.getSize(fila).height, greaterThanOrEqualTo(48));
      }
    });

    testWidgets('inválido: sin pasos no dibuja nada ni falla', (t) async {
      await t.pumpWidget(_montar(const []));
      expect(find.byType(Text), findsNothing);
      expect(t.takeException(), isNull);
    });
  });
}
