import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_diseno/moviles/celebracion_de_exito.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte_registrado.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

SalidaCobro _cobro(
  SalidaCobroEstadoObligacionEnum estado, {
  bool esNuevo = true,
}) => SalidaCobro(
  pagoId: 'pago-sintetico',
  obligacionId: 'obligacion-sintetica',
  estadoObligacion: estado,
  pendiente: Dinero(monto: '0.00', moneda: DineroMonedaEnum.BOB),
  esNuevo: esNuevo,
);

/// H6.S2.M9: la celebración con confeti solo con el éxito confirmado por el servidor.
void main() {
  Future<void> montar(WidgetTester t, SalidaCobro r, {bool reducir = false}) =>
      t.pumpWidget(
        MediaQuery(
          data: MediaQueryData(disableAnimations: reducir),
          child: MaterialApp(
            theme: temaDesde(Tokens.claro, Brightness.light),
            home: Scaffold(body: AporteRegistrado(resultado: r)),
          ),
        ),
      );

  testWidgets('correcto: PAGADO y nuevo celebra con confeti', (t) async {
    await montar(t, _cobro(SalidaCobroEstadoObligacionEnum.PAGADO));
    await t.pump();
    await t.pump(const Duration(milliseconds: 100));
    final c = t.widget<CelebracionDeExito>(find.byType(CelebracionDeExito));
    expect(c.confeti, isTrue);
    await t.pump(const Duration(seconds: 3));
    await t.pumpAndSettle();
    expect(find.byType(CelebracionDeExito), findsNothing);
  });

  testWidgets('límite: el reintento idempotente (esNuevo falso) no celebra', (
    t,
  ) async {
    await montar(
      t,
      _cobro(SalidaCobroEstadoObligacionEnum.PAGADO, esNuevo: false),
    );
    await t.pump();
    await t.pump(const Duration(milliseconds: 100));
    expect(find.byType(CelebracionDeExito), findsNothing);
  });

  testWidgets('inválido: pendiente, parcial, mora o vencida no celebran', (
    t,
  ) async {
    for (final e in [
      SalidaCobroEstadoObligacionEnum.PENDIENTE,
      SalidaCobroEstadoObligacionEnum.PAGADO_PARCIAL,
      SalidaCobroEstadoObligacionEnum.EN_MORA,
      SalidaCobroEstadoObligacionEnum.VENCIDO,
    ]) {
      await montar(t, _cobro(e));
      await t.pump();
      await t.pump(const Duration(milliseconds: 100));
      expect(find.byType(CelebracionDeExito), findsNothing, reason: e.name);
      expect(AporteRegistrado.celebra(_cobro(e)), isFalse, reason: e.name);
    }
  });
}
