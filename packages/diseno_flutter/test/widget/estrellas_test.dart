import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/estrellas.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Las estrellas de la tienda (CU-140 lectura, CU-141/142 entrada). El promedio es CADENA
/// (contrato `^[1-5]\.\d$`): se prueba que nunca pasa por double y que lo que sale del
/// contrato no se dibuja como una nota.
void main() {
  group('decimasDe', () {
    test(
      'correcto: «4.3» son 43 décimas',
      () => expect(Estrellas.decimasDe('4.3'), 43),
    );
    test('límite: «1.0» y «5.0»', () {
      expect(Estrellas.decimasDe('1.0'), 10);
      expect(Estrellas.decimasDe('5.0'), 50);
    });
    test('inválido: fuera del contrato es null', () {
      for (final malo in [
        null,
        '',
        '0.9',
        '5.1',
        '4',
        '4.35',
        '4,3',
        'NaN',
        '6.0',
      ]) {
        expect(Estrellas.decimasDe(malo), isNull, reason: '$malo');
      }
    });
  });

  testWidgets(
    'lectura correcto: número con coma, cantidad y nombre accesible',
    (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(const Estrellas(promedio: '4.3', cantidad: 12)),
      );
      expect(find.text('4,3'), findsOneWidget);
      expect(find.text('(12 reseñas)'), findsOneWidget);
      expect(find.byIcon(IconosDeMarca.estrellaLlena), findsNWidgets(4));
      expect(find.byIcon(IconosDeMarca.estrellaMedia), findsOneWidget);
      expect(
        t.getSemantics(find.byType(Estrellas)),
        matchesSemantics(label: 'Calificación 4,3 de 5, 12 reseñas'),
      );
    },
  );

  testWidgets(
    'lectura límite: una reseña en singular; compacta muestra una estrella',
    (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(const Estrellas(promedio: '5.0', cantidad: 1, compacta: true)),
      );
      expect(find.text('(1 reseña)'), findsOneWidget);
      expect(find.byIcon(IconosDeMarca.estrellaLlena), findsOneWidget);
    },
  );

  testWidgets(
    'lectura límite: sin reseñas dice que no hay, no dibuja cero estrellas',
    (t) async {
      pantallaChica(t);
      await t.pumpWidget(conTema(const Estrellas(promedio: null, cantidad: 0)));
      expect(find.text('Sin reseñas todavía'), findsOneWidget);
      expect(find.byIcon(IconosDeMarca.estrellaLlena), findsNothing);
    },
  );

  testWidgets(
    'lectura inválido: un promedio fuera del contrato se trata como sin reseñas',
    (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(const Estrellas(promedio: '7.5', cantidad: 3)),
      );
      expect(t.takeException(), isNull);
      expect(find.text('Sin reseñas todavía'), findsOneWidget);
    },
  );

  testWidgets('entrada: cinco botones de 48 dp; elegir avisa el número', (
    t,
  ) async {
    pantallaChica(t);
    final asa = t.ensureSemantics();
    var valor = 0;
    await t.pumpWidget(
      conTema(
        StatefulBuilder(
          builder: (context, setState) => ElegirEstrellas(
            etiqueta: 'El producto',
            valor: valor,
            onChanged: (v) => setState(() => valor = v),
          ),
        ),
      ),
    );
    expect(find.text('El producto'), findsOneWidget);
    await t.tap(find.byTooltip('4 de 5'));
    await t.pump();
    expect(valor, 4);
    expect(find.byIcon(IconosDeMarca.estrellaLlena), findsNWidgets(4));
    await expectLater(t, meetsGuideline(androidTapTargetGuideline));
    await expectLater(t, meetsGuideline(labeledTapTargetGuideline));
    asa.dispose();
  });

  testWidgets('entrada límite: sin onChanged (enviando) no cambia', (t) async {
    pantallaChica(t);
    await t.pumpWidget(
      conTema(
        const ElegirEstrellas(etiqueta: 'El socio', valor: 2, onChanged: null),
      ),
    );
    await t.tap(find.byTooltip('5 de 5'));
    await t.pump();
    expect(find.byIcon(IconosDeMarca.estrellaLlena), findsNWidgets(2));
  });

  testWidgets('entrada inválido: el error se ve debajo y es región viva', (
    t,
  ) async {
    pantallaChica(t);
    await t.pumpWidget(
      conTema(
        ElegirEstrellas(
          etiqueta: 'El producto',
          valor: 0,
          onChanged: (_) {},
          error: 'Elegí de 1 a 5 estrellas para el producto.',
        ),
      ),
    );
    expect(
      find.text('Elegí de 1 a 5 estrellas para el producto.'),
      findsOneWidget,
    );
    expect(find.byIcon(IconosDeMarca.falloDeCarga), findsOneWidget);
  });

  testWidgets('contraste: claro y oscuro', (t) async {
    final asa = t.ensureSemantics();
    for (final brillo in [Brightness.light, Brightness.dark]) {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(
          const Column(
            children: [
              Estrellas(promedio: '3.5', cantidad: 8),
              Estrellas(promedio: null, cantidad: 0),
            ],
          ),
          brillo: brillo,
        ),
      );
      await expectLater(t, meetsGuideline(textContrastGuideline));
    }
    asa.dispose();
  });
}
