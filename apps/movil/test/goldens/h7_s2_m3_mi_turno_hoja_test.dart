import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_cobrar_mi_turno.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// H7.S2.M3 — la hoja de «Compartir tu tarjeta»: importe oculto por defecto y mostrado si la
/// persona lo enciende. Datos sintéticos.
const _cobro = MiCobro(
  grupoId: 'c6900000-0000-4000-8000-0000000000f1',
  turnoId: 'c6900000-0000-4000-8000-0000000000a1',
  turnoNumero: 3,
  entrega: MiEntrega(
    entregaId: 'c6900000-0000-4000-8000-0000000000b1',
    estado: 'ENTREGADA',
    moneda: 'BOB',
    bruto: Importe(monto: '2500.00', moneda: 'BOB'),
    deducciones: [],
    totalDeducciones: Importe(monto: '0.00', moneda: 'BOB'),
    neto: Importe(monto: '2500.00', moneda: 'BOB'),
  ),
);

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final ancho in [360.0, 412.0, 600.0]) {
    for (final brillo in [Brightness.light, Brightness.dark]) {
      for (final mostrar in [false, true]) {
        final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
        final estado = mostrar ? 'con-importe' : 'oculto';
        testWidgets('hoja de compartir · $estado · $tema · ${ancho.toInt()}', (
          t,
        ) async {
          t.view.physicalSize = Size(ancho, 915);
          t.view.devicePixelRatio = 1;
          t.platformDispatcher.textScaleFactorTestValue = 1.3;
          addTearDown(t.view.reset);
          addTearDown(t.platformDispatcher.clearAllTestValues);
          await t.pumpWidget(
            conApp(
              Scaffold(
                body: SingleChildScrollView(
                  child: VistaDelCobro(
                    ahora: DateTime.utc(2026, 12, 1),
                    cobro: _cobro,
                    nombre: 'Pasanaku de prueba',
                  ),
                ),
              ),
              dio: dioSimulado().dio,
              brillo: brillo,
              movimientoReducido: true,
              sinCintaDeDepuracion: true,
            ),
          );
          await t.pump();
          await t.ensureVisible(
            find.byKey(const ValueKey('compartir-mi-turno')),
          );
          await t.pumpAndSettle();
          await t.tap(find.byKey(const ValueKey('compartir-mi-turno')));
          await t.pumpAndSettle();
          if (mostrar) {
            await t.ensureVisible(
              find.byKey(const ValueKey('mostrar-importe')),
            );
            await t.tap(find.byKey(const ValueKey('mostrar-importe')));
            await t.pumpAndSettle();
          }
          expect(t.takeException(), isNull);
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile(
              'goldens/h7-s2-m3-hoja-$estado-$tema-${ancho.toInt()}.png',
            ),
          );
        });
      }
    }
  }
}
