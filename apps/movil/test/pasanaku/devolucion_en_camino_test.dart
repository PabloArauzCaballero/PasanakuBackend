import 'package:aportaya_movil/pantallas/pasanaku/aporte/cuota_a_pagar.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligacion_abierta.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligaciones_por_api.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/saldo_para_la_cuota.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Un reembolso aprobado está en camino hasta que el libro lo confirma (aportes 4.16.0).
/// Cuerpo doblado con la forma del contrato (regla 65).
void main() {
  Map<String, dynamic> cuerpo([Map<String, dynamic>? enCamino]) => {
    'obligacionId': '68a98585-2854-4b71-80fd-5ef490fe60f6',
    'grupoId': '5f0c1a6e-2b0e-4c1d-9a51-7d7a2b9e0c01',
    'periodoId': '5f0c1a6e-2b0e-4c1d-9a51-7d7a2b9e0c03',
    'tipo': 'APORTE_PERIODICO',
    'pendiente': {'monto': '40.00', 'moneda': 'BOB'},
    'estado': 'PAGADO_PARCIAL',
    'vence': '2026-12-10',
    'devolucionEnCamino': ?enCamino,
  };

  Future<void> ver(WidgetTester t, ObligacionAbierta o) async {
    await t.pumpWidget(
      conApp(
        Scaffold(
          body: SingleChildScrollView(
            child: LecturaDeLaCuota(
              cuota: AsyncData(o),
              saldo: const SaldoLeyendo(),
              reintentar: () {},
            ),
          ),
        ),
        dio: dioSimulado().dio,
      ),
    );
    await t.pump();
  }

  testWidgets('con una devolución aprobada, dice cuánto viene en camino', (
    t,
  ) async {
    await ver(
      t,
      obligacionDesdeJson(cuerpo({'monto': '40.00', 'moneda': 'BOB'})),
    );
    expect(find.text('Devolución de Bs 40,00 en camino'), findsOneWidget);
    expect(find.textContaining('Todavía no llegó'), findsOneWidget);
  });

  testWidgets('sin el campo (servidor anterior o ya acreditada) no dice nada', (
    t,
  ) async {
    await ver(t, obligacionDesdeJson(cuerpo()));
    expect(find.textContaining('en camino'), findsNothing);
  });

  test('un importe con mala forma es una falla de contrato', () {
    expect(
      () => obligacionDesdeJson(cuerpo({'monto': '-1', 'moneda': 'BOB'})),
      throwsA(isA<CuotaIlegible>()),
    );
  });
}
