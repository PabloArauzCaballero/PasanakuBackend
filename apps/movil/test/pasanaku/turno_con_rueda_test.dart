import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart'
    show PaqueteDelSorteo;
import 'package:aportaya_diseno/atomos/rueda.dart';
import 'package:aportaya_diseno/moleculas/riel_de_turnos.dart';
import 'package:aportaya_diseno/organismos/panel_sorteo.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/paquete_del_sorteo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_turno.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// H6.S2.M7: la rueda es la protagonista de «El turno del grupo». Datos SINTÉTICOS.
PaqueteDelSorteo _paquete() => PaqueteDelSorteo(
  sorteoId: 's',
  hashComprometido: 'h',
  metodo: 'm',
  cuposEnOrdenOriginal: const [1, 2, 3],
  ordenPublicado: const [1, 2, 3],
);

Future<void> _abrir(
  WidgetTester t, {
  required int total,
  required int mio,
  required int actual,
  PaqueteDelSorteo? paquete,
}) async {
  t.view.physicalSize = const Size(412, 915);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  await t.pumpWidget(
    ProviderScope(
      overrides: [
        paqueteDelSorteoProvider.overrideWith(
          (ref, id) async => paquete ?? _paquete(),
        ),
      ],
      child: MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: PantallaTurno(
          sorteoId: 's',
          total: total,
          miTurno: mio,
          turnoActual: actual,
        ),
      ),
    ),
  );
  await t.pump(const Duration(seconds: 1));
}

void main() {
  testWidgets('correcto: rueda con un tramo por turno', (t) async {
    await _abrir(t, total: 12, mio: 5, actual: 3);
    final r = t.widget<Rueda>(find.byType(Rueda));
    expect((r.turnos, r.cobrados, r.miTurno, r.turnoActual), (12, 2, 4, 2));
    expect(r.diametro, 200);
  });

  testWidgets('límite: un solo turno, el mío y el actual', (t) async {
    await _abrir(t, total: 1, mio: 1, actual: 1);
    final r = t.widget<Rueda>(find.byType(Rueda));
    expect((r.turnos, r.cobrados, r.miTurno, r.turnoActual), (1, 0, 0, 0));
  });

  testWidgets('inválido: sin turnos no hay rueda ni se cae', (t) async {
    await _abrir(t, total: 0, mio: 0, actual: 0);
    expect(find.byType(Rueda), findsNothing);
    // Peor caso (H8.S2.M2): sin turnos tampoco hay riel que diga «Turno 0 de 0 · te toca ahora».
    expect(find.byType(RielDeTurnos), findsNothing);
    expect(find.textContaining('te toca ahora'), findsNothing);
    expect(t.takeException(), isNull);
  });

  testWidgets('inválido: mi turno fuera de rango no se marca', (t) async {
    await _abrir(t, total: 4, mio: 9, actual: 7);
    final r = t.widget<Rueda>(find.byType(Rueda));
    expect((r.cobrados, r.miTurno, r.turnoActual), (4, null, null));
  });

  // H6.S2.M7 · el momento del sorteo se revela solo cuando la semilla ya se reveló.
  testWidgets('límite: sin semilla revelada el panel no se revela', (t) async {
    await _abrir(t, total: 3, mio: 1, actual: 1);
    await t.pump(const Duration(seconds: 2));
    expect(t.widget<PanelSorteo>(find.byType(PanelSorteo)).revelar, isFalse);
    expect(find.text('Semilla revelada'), findsNothing);
  });

  testWidgets('correcto: con semilla revelada el panel se revela', (t) async {
    await _abrir(
      t,
      total: 3,
      mio: 1,
      actual: 1,
      paquete: PaqueteDelSorteo(
        sorteoId: 's',
        hashComprometido: 'h',
        metodo: 'm',
        semillaRevelada: 'semilla-sintetica',
        cuposEnOrdenOriginal: const [1, 2, 3],
        ordenPublicado: const [1, 2, 3],
      ),
    );
    await t.pump(const Duration(seconds: 2));
    expect(t.widget<PanelSorteo>(find.byType(PanelSorteo)).revelar, isTrue);
    expect(find.text('Semilla revelada'), findsOneWidget);
  });
}
