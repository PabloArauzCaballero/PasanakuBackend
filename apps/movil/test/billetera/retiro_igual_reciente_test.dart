import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/dominio/cu10_seguimiento_de_recarga.dart'
    show ahoraProvider;
import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';

/// H7.S2.M4 · matar la app durante un retiro: el pedido pudo haber salido. Al volver, pedir otro
/// igual avisa antes del código. Servidor DOBLE (`comun_retiro.dart`); datos SINTÉTICOS.
const _cuenta = '11111111-1111-4111-8111-111111111111';

void main() {
  // El retiro del doble se pidió a las 14:05 UTC, por Bs 50,00.
  Future<void> montar(
    WidgetTester t, {
    required Duration despues,
    String estado = 'AUTORIZADA',
    bool caido = false,
  }) async {
    t.view.physicalSize = const Size(412, 1400);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final ahora = DateTime.utc(2026, 12, 25, 14, 5).add(despues);
    final (:dio, :adaptador) = dioSimulado();
    conRetiroDisponible(adaptador, anteriores: [miRetiroJson(estado: estado)]);
    if (caido) {
      adaptador.onGet(
        RegExp(r'/billetera/[^/]+/retiros$'),
        (s) => s.reply(503, {
          'codigo': 'AP-GW-503',
          'mensaje': 'x',
          'trazaId': 't',
        }),
      );
    }
    conSegundoFactor(adaptador);
    await t.pumpWidget(
      conApp(
        const PantallaRetirar(cuentaId: _cuenta),
        dio: dio,
        movimientoReducido: true,
        extra: [ahoraProvider.overrideWithValue(() => ahora)],
      ),
    );
    await asentar(t);
  }

  final aviso = find.text('¿Es otro retiro?');
  final codigo = find.byType(CampoOTP);

  testWidgets(
    'correcto: ya pidió uno igual hace 2 minutos → avisa antes del código; cancelar no lo pide',
    (t) async {
      await montar(t, despues: const Duration(minutes: 2));
      await llegarAlCodigo(t);
      expect(aviso, findsOneWidget);
      expect(
        find.text('Ya pediste retirar Bs 50,00 hace 2 minutos.'),
        findsOneWidget,
      );
      await t.tap(find.text('Cancelar'));
      await asentar(t);
      expect(codigo, findsNothing);
      await t.tap(find.text('Confirmar con tu segundo factor'));
      await asentar(t);
      await t.tap(find.text('Sí, es otro retiro'));
      await asentar(t);
      expect(codigo, findsOneWidget);
    },
  );

  for (final (nombre, despues, estado) in [
    ('pasaron 11 minutos', const Duration(minutes: 11), 'AUTORIZADA'),
    ('el anterior fue rechazado', const Duration(minutes: 1), 'RECHAZADA'),
    ('el anterior fue devuelto', const Duration(minutes: 1), 'REVERSADA'),
  ]) {
    testWidgets('límite: $nombre → directo al código', (t) async {
      await montar(t, despues: despues, estado: estado);
      await llegarAlCodigo(t);
      expect(aviso, findsNothing);
      expect(codigo, findsOneWidget);
    });
  }

  testWidgets('límite: otro importe → directo al código', (t) async {
    await montar(t, despues: const Duration(minutes: 1));
    await llegarAlCodigo(t, monto: '51');
    expect(aviso, findsNothing);
    expect(codigo, findsOneWidget);
  });

  testWidgets('inválido: no se pudo mirar → lo dice', (t) async {
    await montar(t, despues: const Duration(minutes: 1), caido: true);
    await llegarAlCodigo(t);
    expect(find.text('No pudimos revisar tus retiros'), findsOneWidget);
    expect(codigo, findsNothing);
  });
}
