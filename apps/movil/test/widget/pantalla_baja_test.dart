import 'dart:async';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cu09_baja_propia.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_baja.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// Doble del contrato `PuertoDeBajaPropia` (regla 65): `identidad` no publica CU-09 para el
/// propio titular. Verificado contra el doble, no contra el servidor.
class _Doble implements PuertoDeBajaPropia {
  _Doble(this.respuesta);
  final Future<ResultadoDeBaja> Function() respuesta;
  final claves = <String>[];
  @override
  Future<ResultadoDeBaja> solicitar({required String claveDeIdempotencia}) {
    claves.add(claveDeIdempotencia);
    return respuesta();
  }
}

/// H6.S4.M3 · la baja propia, en los tres niveles del contrato.
void main() {
  Future<_Doble> montar(
    WidgetTester tester,
    Future<ResultadoDeBaja> Function() r,
  ) async {
    tester.view.physicalSize = const Size(412, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final doble = _Doble(r);
    await tester.pumpWidget(
      ProviderScope(
        retry: (retryCount, error) => null,
        overrides: [puertoDeBajaPropiaProvider.overrideWithValue(doble)],
        child: MaterialApp(
          theme: temaDesde(Tokens.claro, Brightness.light),
          home: const PantallaDeBaja(),
        ),
      ),
    );
    return doble;
  }

  Future<void> confirmar(WidgetTester tester) async {
    await tester.tap(find.text('Dar de baja mi cuenta'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Confirmar baja'));
    await tester.pumpAndSettle();
  }

  testWidgets('la baja pide confirmación en una hoja y permite cancelar', (
    tester,
  ) async {
    final doble = await montar(tester, () async => const BajaSolicitada());
    await tester.tap(find.text('Dar de baja mi cuenta'));
    await tester.pumpAndSettle();

    expect(find.text('Dar de baja tu cuenta'), findsWidgets);
    expect(find.text('Cancelar'), findsOneWidget);
    expect(find.byType(BottomSheet), findsOneWidget);

    await tester.tap(find.text('Cancelar'));
    await tester.pumpAndSettle();
    expect(find.byType(BottomSheet), findsNothing);
    expect(doble.claves, isEmpty, reason: 'cancelar no pide nada al servidor');
  });

  testWidgets(
    'correcto: confirmar pide la baja una vez y muestra el pedido recibido',
    (tester) async {
      final doble = await montar(tester, () async => const BajaSolicitada());
      await confirmar(tester);
      expect(doble.claves, hasLength(1));
      expect(find.text('Recibimos tu pedido de baja'), findsOneWidget);
      expect(find.text('Dar de baja mi cuenta'), findsNothing);
    },
  );

  testWidgets(
    'límite: rechazo por saldo o por cupos lo dice en palabras y deja volver a pedir',
    (tester) async {
      for (final (motivo, titulo) in [
        (MotivoDeNoBaja.saldoPendiente, 'Todavía tenés saldo en tu billetera'),
        (MotivoDeNoBaja.cuposActivos, 'Todavía tenés cupos activos'),
      ]) {
        await montar(tester, () async => BajaRechazada(motivo));
        await confirmar(tester);
        expect(find.text(titulo), findsOneWidget);
        expect(find.text('Dar de baja mi cuenta'), findsOneWidget);
        expect(find.text('Recibimos tu pedido de baja'), findsNothing);
      }
    },
  );

  testWidgets('inválido: sin contrato no inventa un éxito', (tester) async {
    await montar(tester, () async => const BajaNoDisponible());
    await confirmar(tester);
    expect(
      find.text('La baja todavía no se puede pedir desde la app'),
      findsOneWidget,
    );
    expect(find.text('Recibimos tu pedido de baja'), findsNothing);
  });

  testWidgets(
    'inválido: el servidor cae → error accionable y el reintento conserva la clave',
    (tester) async {
      var llamadas = 0;
      final doble = await montar(tester, () async {
        llamadas++;
        if (llamadas == 1) throw Exception('sin red');
        return const BajaSolicitada();
      });
      await confirmar(tester);
      expect(find.text('No pudimos enviar tu pedido'), findsOneWidget);
      await tester.tap(find.text('Probar de nuevo'));
      await tester.pumpAndSettle();
      expect(find.text('Recibimos tu pedido de baja'), findsOneWidget);
      expect(doble.claves, hasLength(2));
      expect(
        doble.claves[0],
        doble.claves[1],
        reason: 'misma clave: no pide dos bajas',
      );
    },
  );

  testWidgets(
    'sin doble envío: mientras el pedido está en curso el botón no responde',
    (tester) async {
      final pendiente = Completer<ResultadoDeBaja>();
      final doble = await montar(tester, () => pendiente.future);
      await tester.tap(find.text('Dar de baja mi cuenta'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Confirmar baja'));
      await tester.pump();
      await tester.tap(
        find.descendant(
          of: find.byType(PantallaDeBaja),
          matching: find.byType(Boton),
        ),
        warnIfMissed: false,
      );
      await tester.pump();
      expect(doble.claves, hasLength(1));
      pendiente.complete(const BajaSolicitada());
      await tester.pumpAndSettle();
      expect(doble.claves, hasLength(1));
    },
  );
}
