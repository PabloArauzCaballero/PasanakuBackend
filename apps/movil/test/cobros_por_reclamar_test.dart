import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cu245_cobros_por_reclamar.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_de_cobros_por_reclamar.dart';
import 'package:aportaya_movil/pantallas/billetera/textos_de_cobros.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

CobroPorReclamar _cobro({
  String? estado,
  int dias = 3,
  bool delNegocio = false,
}) => CobroPorReclamar(
  delNegocio: delNegocio,
  reversoId: 'r1',
  monto: '30.00',
  moneda: 'BOB',
  fechaLimite: DateTime.now().add(Duration(days: dias)),
  estado: estado,
);

Future<void> _montar(
  WidgetTester t,
  Future<List<CobroPorReclamar>> Function() leer, {
  Future<void> Function(String, String)? presentar,
}) async {
  await t.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        cobrosPorReclamarProvider.overrideWith((ref) => leer()),
        if (presentar != null)
          presentarReclamoProvider.overrideWithValue(presentar),
      ],
      child: MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: const PantallaDeCobrosPorReclamar(),
      ),
    ),
  );
}

void main() {
  testWidgets('vacío: dice por qué no hay nada', (t) async {
    await _montar(t, () async => []);
    await t.pumpAndSettle();
    expect(find.text(TextosDeCobros.vacioTitulo), findsOneWidget);
  });

  testWidgets('error: se puede reintentar', (t) async {
    var veces = 0;
    await _montar(t, () async {
      if (veces++ == 0) throw Exception('sin red');
      return [];
    });
    await t.pumpAndSettle();
    await t.tap(find.byType(FilledButton));
    await t.pumpAndSettle();
    expect(find.text(TextosDeCobros.vacioTitulo), findsOneWidget);
  });

  testWidgets('dentro del plazo: un motivo corto no se envía; uno largo sí', (
    t,
  ) async {
    final enviados = <String>[];
    await _montar(
      t,
      () async => [_cobro()],
      presentar: (_, motivo) async {
        enviados.add(motivo);
      },
    );
    await t.pumpAndSettle();
    await t.enterText(find.byType(TextField), 'corto');
    await t.tap(find.text(TextosDeCobros.reclamar));
    await t.pumpAndSettle();
    expect(enviados, isEmpty);
    expect(find.text(TextosDeCobros.corto), findsOneWidget);

    const motivo = 'No reconozco ese cobro, esa plata era mía';
    await t.enterText(find.byType(TextField), motivo);
    await t.tap(find.text(TextosDeCobros.reclamar));
    await t.pumpAndSettle();
    expect(enviados, [motivo]);
  });

  testWidgets('si el envío falla, lo escrito se conserva', (t) async {
    const motivo = 'No reconozco ese cobro, esa plata era mía';
    await _montar(
      t,
      () async => [_cobro()],
      presentar: (_, _) async => throw Exception('sin red'),
    );
    await t.pumpAndSettle();
    await t.enterText(find.byType(TextField), motivo);
    await t.tap(find.text(TextosDeCobros.reclamar));
    await t.pumpAndSettle();
    expect(find.text(motivo), findsOneWidget);
  });

  testWidgets('vencido o en revisión: no se ofrece reclamar', (t) async {
    for (final c in [_cobro(dias: -1), _cobro(estado: 'ABIERTO')]) {
      await _montar(t, () async => [c]);
      await t.pumpAndSettle();
      expect(find.text(TextosDeCobros.reclamar), findsNothing);
      await t.pumpWidget(const SizedBox.shrink());
    }
  });

  testWidgets('el cobro de un negocio dice que no es de la persona', (t) async {
    await _montar(t, () async => [_cobro(delNegocio: true)]);
    await t.pumpAndSettle();
    expect(find.text(TextosDeCobros.delNegocio), findsOneWidget);
  });
}
