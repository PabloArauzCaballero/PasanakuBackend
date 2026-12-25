import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/barra_de_pasos.dart';
import 'package:aportaya_diseno/moleculas/pestanas.dart';
import 'package:aportaya_diseno/moleculas/riel_de_turnos.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/moleculas/tarjeta_k_p_i.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4.S2.M7: Alerta, Panel, Pestanas, BarraDePasos, TarjetaKPI y RielDeTurnos con el
/// lenguaje de ADR-053. Correcto: lo nuevo se ve; límite: texto grande y un solo
/// elemento; inválido: sin color, el sentido sigue en el ícono y las palabras.
void main() {
  testWidgets('Alerta: ícono de marca por tono, en círculo tintado', (
    tester,
  ) async {
    for (final (tono, icono) in [
      (Tono.ok, IconosDeMarca.estadoOk),
      (Tono.aviso, IconosDeMarca.estadoAviso),
      (Tono.error, IconosDeMarca.estadoError),
      (Tono.info, IconosDeMarca.estadoInfo),
    ]) {
      await tester.pumpWidget(conTema(Alerta(titulo: 'Aviso', tono: tono)));
      expect(find.byIcon(icono), findsOneWidget);
    }
    expect(find.byIcon(Icons.info_outline), findsNothing);
  });

  testWidgets('Alerta con texto al 200 % no desborda', (tester) async {
    await tester.pumpWidget(
      conTema(
        const Alerta(
          titulo: 'Tu cuenta está en revisión',
          detalle: 'Te avisamos apenas terminemos de revisar tus documentos.',
        ),
        escala: 2,
      ),
    );
    expect(tester.takeException(), isNull);
  });

  testWidgets('Pestanas: la activa es la única elevada y tocar cambia', (
    tester,
  ) async {
    final semantica = tester.ensureSemantics();
    var actual = 0;
    await tester.pumpWidget(
      conTema(
        StatefulBuilder(
          builder: (context, set) => Pestanas(
            titulos: const ['Todos', 'Entradas', 'Salidas'],
            actual: actual,
            onChanged: (i) => set(() => actual = i),
          ),
        ),
      ),
    );
    expect(find.bySemanticsLabel(RegExp('Todos')), findsOneWidget);
    await tester.tap(find.text('Salidas'));
    await tester.pumpAndSettle();
    expect(actual, 2);
    final elevadas = tester
        .widgetList<AnimatedContainer>(find.byType(AnimatedContainer))
        .where((c) => (c.decoration! as BoxDecoration).boxShadow != null);
    expect(elevadas, hasLength(1));
    semantica.dispose();
  });

  testWidgets('Pestanas: una sola pestaña y alto táctil >= 40 dentro de 48', (
    tester,
  ) async {
    await tester.pumpWidget(
      conTema(Pestanas(titulos: const ['Única'], actual: 0, onChanged: (_) {})),
    );
    expect(find.text('Única'), findsOneWidget);
    expect(
      tester.getSize(find.byType(Pestanas)).height,
      greaterThanOrEqualTo(48),
    );
  });

  testWidgets('BarraDePasos: anuncia el paso entero y no desborda con 1 paso', (
    tester,
  ) async {
    final semantica = tester.ensureSemantics();
    await tester.pumpWidget(
      conTema(const BarraDePasos(total: 1, actual: 1, nombre: 'Único')),
    );
    expect(find.bySemanticsLabel('Paso 1 de 1: Único'), findsOneWidget);
    semantica.dispose();
  });

  testWidgets('TarjetaKPI: la variación lleva ícono además del color', (
    tester,
  ) async {
    await tester.pumpWidget(
      conTema(
        const TarjetaKPI(
          titulo: 'Mora',
          valor: Text('7,4 %'),
          variacion: '+1,2 puntos',
          tono: Tono.error,
        ),
      ),
    );
    expect(find.byIcon(IconosDeMarca.estadoError), findsOneWidget);
    expect(find.text('+1,2 puntos'), findsOneWidget);
    // Sin variación no hay ícono suelto.
    await tester.pumpWidget(
      conTema(const TarjetaKPI(titulo: 'Mora', valor: Text('7,4 %'))),
    );
    expect(find.byIcon(IconosDeMarca.estadoError), findsNothing);
  });

  testWidgets('RielDeTurnos: tu turno lleva halo y 30 turnos no desbordan', (
    tester,
  ) async {
    for (final brillo in Brightness.values) {
      await tester.pumpWidget(
        conTema(
          const RielDeTurnos(total: 30, actual: 4, mio: 9),
          brillo: brillo,
        ),
      );
      // El turno actual pulsa sin parar: no se puede esperar a que se aquiete.
      await tester.pump(const Duration(seconds: 1));
      final tokens = brillo == Brightness.dark ? Tokens.oscuro : Tokens.claro;
      final circulo = tester.widget<Container>(
        find
            .descendant(
              of: find.byKey(const ValueKey('turno-9')),
              matching: find.byType(Container),
            )
            .first,
      );
      expect(
        (circulo.decoration! as BoxDecoration).boxShadow!.single.color,
        tokens.halo,
      );
      final otro = tester.widget<Container>(
        find
            .descendant(
              of: find.byKey(const ValueKey('turno-8')),
              matching: find.byType(Container),
            )
            .first,
      );
      expect((otro.decoration! as BoxDecoration).boxShadow, isNull);
      expect(tester.takeException(), isNull);
    }
  });

  testWidgets('Panel: sin borde en claro (sombra), con borde en oscuro', (
    tester,
  ) async {
    BoxDecoration decoracion() =>
        tester
                .widget<DecoratedBox>(
                  find
                      .descendant(
                        of: find.byType(Panel),
                        matching: find.byType(DecoratedBox),
                      )
                      .first,
                )
                .decoration
            as BoxDecoration;
    await tester.pumpWidget(conTema(const Panel(hijo: Text('x'))));
    expect(decoracion().border, isNull);
    expect(decoracion().boxShadow, isNotEmpty);
    await tester.pumpWidget(
      conTema(const Panel(hijo: Text('x')), brillo: Brightness.dark),
    );
    await tester.pumpAndSettle();
    expect(decoracion().border, isNotNull);
    expect(decoracion().boxShadow, isNull);
  });
}
