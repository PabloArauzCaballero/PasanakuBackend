import 'dart:async';

import 'package:aportaya_movil/pantallas/reputacion/dominio/racha_y_avance.dart';
import 'package:aportaya_movil/pantallas/reputacion/pantalla_racha_y_avance.dart';
import 'package:aportaya_movil/pantallas/reputacion/textos_de_racha.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// H3.S7.M4 — la racha, las insignias y el avance del grupo («8 de 10 pagaron») con los cuatro estados, en tres
/// anchos y los dos temas. Los datos vienen de un DOBLE declarado de [PuertoDeRachaYAvance] (regla 65): hoy no
/// existe el endpoint que los entregue. Datos sintéticos.
class _Doble implements PuertoDeRachaYAvance {
  _Doble(this._respuesta);
  final Future<RachaYAvance> Function() _respuesta;
  @override
  Future<RachaYAvance> de(String grupoId) => _respuesta();
}

const _grupo = 'gggggggg-0000-4000-8000-000000000001';

const _conDatos = RachaYAvance(
  racha: RachaDeLaPersona(meses: 5, hito: 12),
  insignias: [
    InsigniaDeLaPersona(
      nombre: 'Seis meses al día',
      descripcion: 'Seis cuotas confirmadas seguidas.',
      conseguida: true,
    ),
    InsigniaDeLaPersona(
      nombre: 'Doce meses sin mora',
      descripcion: 'Un año entero sin una sola cuota atrasada.',
      conseguida: false,
    ),
  ],
  avance: AvanceDelGrupo(
    pagaron: 8,
    total: 10,
    faltanVisible: true,
    faltan: ['Participante 3', 'Participante 7'],
  ),
);

enum _Estado { cargando, datos, vacio, error }

Future<RachaYAvance> Function() _respuesta(_Estado e) => switch (e) {
  _Estado.cargando => () => Completer<RachaYAvance>().future,
  _Estado.datos => () => Future.value(_conDatos),
  _Estado.vacio => () => Future.value(const RachaYAvance()),
  _Estado.error => () => Future.error(StateError('Fallo sintético')),
};

Future<void> _montar(
  WidgetTester tester,
  Future<RachaYAvance> Function() respuesta, {
  required double ancho,
  required Brightness brillo,
}) async {
  tester.view.physicalSize = Size(ancho, 900);
  tester.view.devicePixelRatio = 1;
  tester.platformDispatcher.textScaleFactorTestValue = 1.3;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
  final (:dio, adaptador: _) = dioSimulado();
  await tester.pumpWidget(
    conApp(
      const PantallaRachaYAvance(grupoId: _grupo),
      dio: dio,
      brillo: brillo,
      movimientoReducido: true,
      extra: [
        puertoDeRachaYAvanceProvider.overrideWithValue(_Doble(respuesta)),
      ],
    ),
  );
}

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final estado in _Estado.values) {
    for (final ancho in [360.0, 412.0, 600.0]) {
      for (final brillo in [Brightness.light, Brightness.dark]) {
        final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
        testWidgets(
          'racha y avance · ${estado.name} · $tema · ${ancho.toInt()} dp',
          (tester) async {
            await _montar(
              tester,
              _respuesta(estado),
              ancho: ancho,
              brillo: brillo,
            );
            if (estado == _Estado.cargando) {
              await tester.pump();
              await tester.pump(const Duration(milliseconds: 100));
            } else {
              await asentar(tester);
            }
            expect(tester.takeException(), isNull);
            switch (estado) {
              case _Estado.cargando:
                expect(
                  find.bySemanticsLabel(TextosDeRacha.cargando),
                  findsWidgets,
                );
              case _Estado.datos:
                // Correcto: el avance se dice con palabras, no solo con la barra.
                expect(find.text('8 de 10 pagaron'), findsOneWidget);
                expect(
                  find.text('Faltan 2 cuotas por confirmar.'),
                  findsOneWidget,
                );
                expect(find.text('Participante 3'), findsOneWidget);
                expect(find.text('Conseguida'), findsOneWidget);
                expect(find.text('Todavía no'), findsOneWidget);
              case _Estado.vacio:
                expect(find.text(TextosDeRacha.tituloVacio), findsOneWidget);
              case _Estado.error:
                // Accionable: hay un reintentar y no se muestra el error crudo.
                expect(find.textContaining('Fallo sintético'), findsNothing);
                expect(find.textContaining('StateError'), findsNothing);
            }
            await expectLater(
              find.byType(PantallaRachaYAvance),
              matchesGoldenFile(
                'goldens/h3-s7-m4-racha-${estado.name}-$tema-${ancho.toInt()}.png',
              ),
            );
          },
        );
      }
    }
  }

  group('límite e inválido', () {
    testWidgets('10 de 10: el grupo completo se dice y no pide a nadie', (
      tester,
    ) async {
      await _montar(
        tester,
        () => Future.value(
          const RachaYAvance(avance: AvanceDelGrupo(pagaron: 10, total: 10)),
        ),
        ancho: 412,
        brillo: Brightness.light,
      );
      await asentar(tester);
      expect(find.text('10 de 10 pagaron'), findsOneWidget);
      expect(find.text(TextosDeRacha.completo), findsOneWidget);
      expect(find.text(TextosDeRacha.faltanOculto), findsNothing);
    });

    testWidgets(
      'si el reglamento no deja ver quién falta, se ve cuántos pero no quiénes',
      (tester) async {
        await _montar(
          tester,
          () => Future.value(
            const RachaYAvance(
              avance: AvanceDelGrupo(
                pagaron: 8,
                total: 10,
                faltan: ['Participante 3'],
              ),
            ),
          ),
          ancho: 412,
          brillo: Brightness.light,
        );
        await asentar(tester);
        expect(find.text('8 de 10 pagaron'), findsOneWidget);
        expect(find.text(TextosDeRacha.faltanOculto), findsOneWidget);
        // El alias llegó en el dato pero NO se pinta: el servidor decide la visibilidad y la UI no la contradice.
        expect(find.text('Participante 3'), findsNothing);
      },
    );

    testWidgets('un grupo sin cupos (0 de 0) es vacío, no «0 de 0 pagaron»', (
      tester,
    ) async {
      await _montar(
        tester,
        () => Future.value(
          const RachaYAvance(avance: AvanceDelGrupo(pagaron: 0, total: 0)),
        ),
        ancho: 412,
        brillo: Brightness.light,
      );
      await asentar(tester);
      expect(find.text('0 de 0 pagaron'), findsNothing);
      expect(find.text(TextosDeRacha.tituloVacio), findsOneWidget);
    });

    testWidgets(
      'sin adaptador del servicio la pantalla cae al estado de error',
      (tester) async {
        tester.view.physicalSize = const Size(412, 900);
        tester.view.devicePixelRatio = 1;
        addTearDown(tester.view.reset);
        final (:dio, adaptador: _) = dioSimulado();
        await tester.pumpWidget(
          conApp(
            const PantallaRachaYAvance(grupoId: _grupo),
            dio: dio,
            movimientoReducido: true,
          ),
        );
        await asentar(tester);
        expect(find.textContaining('StateError'), findsNothing);
        expect(find.text(TextosDeRacha.tituloVacio), findsNothing);
      },
    );
  });
}
