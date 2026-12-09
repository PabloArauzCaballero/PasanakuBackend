import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/desglose_de_la_cuota.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/seccion_de_desglose.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

class _Doble implements PuertoDelDesglose {
  _Doble(this.r);
  final Future<DesgloseDeLaCuota?> Function() r;
  @override
  Future<DesgloseDeLaCuota?> de(String obligacionId) => r();
}

/// H6.S2.M9 · desglose del cobro contra un DOBLE del contrato `PuertoDelDesglose` (regla 65):
/// `aportes` todavía no expone líneas de cobro. Datos sintéticos; verificado contra el doble.
void main() {
  Future<void> montar(
    WidgetTester t,
    Future<DesgloseDeLaCuota?> Function() r,
  ) async {
    await t.pumpWidget(
      ProviderScope(
        retry: (a, b) => null,
        overrides: [puertoDelDesgloseProvider.overrideWithValue(_Doble(r))],
        child: MaterialApp(
          theme: temaDesde(Tokens.claro, Brightness.light),
          home: const Scaffold(body: SeccionDeDesglose(obligacionId: 'o1')),
        ),
      ),
    );
    await t.pumpAndSettle();
  }

  testWidgets('correcto: dos líneas que suman el total se muestran', (t) async {
    await montar(
      t,
      () async => const DesgloseDeLaCuota(
        lineas: [
          (concepto: 'Cuota del período', monto: '500.00'),
          (concepto: 'Cargo de ejemplo', monto: '5.50'),
        ],
        total: '505.50',
        moneda: 'BOB',
      ),
    );
    expect(find.text('Cuota del período'), findsOneWidget);
    expect(find.text('Cargo de ejemplo'), findsOneWidget);
  });

  testWidgets('límite: líneas que no suman el total NO se muestran', (t) async {
    await montar(
      t,
      () async => const DesgloseDeLaCuota(
        lineas: [(concepto: 'Cuota del período', monto: '500.00')],
        total: '505.50',
        moneda: 'BOB',
      ),
    );
    expect(find.text('Cuota del período'), findsNothing);
  });

  testWidgets('límite: sin contrato (null) no dibuja nada', (t) async {
    await montar(t, () async => null);
    expect(find.byType(SizedBox), findsWidgets);
    expect(find.textContaining('Cuota'), findsNothing);
  });

  testWidgets('inválido: si la lectura cae, la pantalla sigue sin romperse', (
    t,
  ) async {
    await montar(t, () async => throw StateError('caído'));
    expect(t.takeException(), isNull);
    expect(find.textContaining('Cuota'), findsNothing);
  });
}
