import 'dart:async';

import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/detalle_del_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_del_grupo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'cargar_fuentes_de_aplicacion.dart';

/// H8.S4.M4 / H10.S3.M1 (alta-atlas): la superficie «detalle de grupo» (`PantallaDelGrupo`,
/// ruta `/pasanaku/grupos/:grupoId`) en {360, 412, 600 dp} × {claro, oscuro} × {principal,
/// cargando, error}, con texto al 130 %. El servidor es un doble del contrato (la prueba
/// cubre la pantalla, no la integración); nombres, importes y códigos son sintéticos.
const _evidencia =
    '../../../../docs/trabajo/2026-10-11-alta-atlas-sesion-premium/'
    'evidencia/h10-visual/';
const _grupo = 'c6900000-0000-4000-8000-0000000000f1';
const _cupos = [
  'c6900000-0000-4000-8000-0000000000a1',
  'c6900000-0000-4000-8000-0000000000a2',
  'c6900000-0000-4000-8000-0000000000a3',
];

enum _Fixture { principal, cargando, error }

Map<String, dynamic> _integrante(
  int n,
  String? nombre,
  String estado, {
  bool organiza = false,
  bool yo = false,
}) => {
  'numero': n,
  'cupoId': _cupos[n - 1],
  'nombre': nombre,
  'estado': estado,
  'esOrganizador': organiza,
  'soyYo': yo,
};

DetalleDelGrupo _detalle() => DetalleDelGrupo.fromJson({
  'grupoId': _grupo,
  'nombre': 'Pasanaku del barrio',
  'estado': 'ABIERTO_A_INSCRIPCION',
  'montoAporte': '500.00',
  'moneda': 'BOB',
  'periodicidad': 'MENSUAL',
  'cuposTotales': 3,
  'cuposOcupados': 2,
  'soyOrganizador': true,
  'debeFirmar': false,
  'reglamento': {'texto': 'Reglamento de prueba.', 'hash': 'c' * 64},
  'integrantes': [
    _integrante(1, 'Rosa Quispe', 'FIRMADO', organiza: true, yo: true),
    _integrante(2, 'Juan Mamani', 'PENDIENTE_FIRMA'),
    _integrante(3, null, 'LIBRE'),
  ],
});

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final ancho in [360, 412, 600]) {
    for (final brillo in [Brightness.light, Brightness.dark]) {
      for (final fixture in _Fixture.values) {
        final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
        testWidgets('detalle de grupo · ${fixture.name} · $tema · $ancho dp', (
          tester,
        ) async {
          final alto = switch (ancho) {
            360 => 740,
            412 => 850,
            _ => 960,
          };
          tester.view.physicalSize = Size(ancho.toDouble(), alto.toDouble());
          tester.view.devicePixelRatio = 1;
          tester.platformDispatcher.textScaleFactorTestValue = 1.3;
          tester.platformDispatcher.accessibilityFeaturesTestValue =
              const FakeAccessibilityFeatures(disableAnimations: true);
          addTearDown(tester.view.reset);
          addTearDown(tester.platformDispatcher.clearAllTestValues);
          addTearDown(
            tester.platformDispatcher.clearAccessibilityFeaturesTestValue,
          );

          await tester.pumpWidget(
            ProviderScope(
              retry: (_, _) => null,
              overrides: [
                detalleDelGrupoProvider(_grupo).overrideWith(
                  (ref) => switch (fixture) {
                    _Fixture.cargando => Completer<DetalleDelGrupo>().future,
                    _Fixture.error => Future<DetalleDelGrupo>.error(
                      StateError('Fallo sintético del detalle'),
                    ),
                    _Fixture.principal => Future.value(_detalle()),
                  },
                ),
              ],
              child: MaterialApp(
                theme: temaDesde(Tokens.claro, Brightness.light),
                darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
                themeMode: brillo == Brightness.light
                    ? ThemeMode.light
                    : ThemeMode.dark,
                home: const PantallaDelGrupo(grupoId: _grupo),
              ),
            ),
          );
          if (fixture == _Fixture.cargando) {
            await tester.pump();
          } else {
            await tester.pumpAndSettle();
          }

          final contexto = tester.element(find.byType(PantallaDelGrupo));
          expect(Theme.of(contexto).brightness, brillo);
          if (fixture == _Fixture.principal) {
            expect(find.text('Rosa Quispe'), findsOneWidget);
            expect(find.text('Cupo libre'), findsOneWidget);
          }
          expect(tester.takeException(), isNull);

          await expectLater(
            find.byType(PantallaDelGrupo),
            matchesGoldenFile(
              '$_evidencia'
              'h10-grupos-detalle-${fixture.name}-$tema-$ancho-130.png',
            ),
          );
        });
      }
    }
  }
}
