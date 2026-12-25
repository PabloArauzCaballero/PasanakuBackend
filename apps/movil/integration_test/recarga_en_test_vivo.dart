// H7.S2.M4 (recarga-simulada) · la app real contra el TEST DESPLEGADO, en simulador o teléfono.
//
// No termina en `_test.dart` a propósito: no corre en CI (necesita TEST y una cuenta sintética).
// Las credenciales las sirve un proceso local en memoria (`apps/movil/scripts/recarga_en_test_vivo.sh`):
// no van al repo, a un archivo ni a un --dart-define (que termina escrito en disco).
import 'dart:convert';
import 'dart:io';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/app.dart';
import 'package:aportaya_movil/pantallas/billetera/textos.dart';
import 'package:aportaya_movil/pantallas/billetera/textos_de_recarga.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

const _puente = 'http://127.0.0.1:5099';

Future<String> _pedir(String ruta) async {
  final cliente = HttpClient();
  try {
    final r = await (await cliente.getUrl(Uri.parse('$_puente$ruta'))).close();
    return await r.transform(utf8.decoder).join();
  } finally {
    cliente.close();
  }
}

Future<void> _esperar(WidgetTester t, Finder f, {int segundos = 40}) async {
  final fin = DateTime.now().add(Duration(seconds: segundos));
  while (DateTime.now().isBefore(fin)) {
    await t.pump(const Duration(milliseconds: 200));
    if (f.evaluate().isNotEmpty) return;
  }
  final vistos = find
      .byType(Text)
      .evaluate()
      .map((e) => (e.widget as Text).data)
      .whereType<String>()
      .take(25)
      .toList();
  await _pedir('/foto/fallo');
  throw TestFailure('No apareció $f. En pantalla: $vistos');
}

Future<void> _foto(WidgetTester t, String nombre) async {
  for (var i = 0; i < 8; i++) {
    await t.pump(const Duration(milliseconds: 150));
  }
  await _pedir('/foto/$nombre');
}

Future<void> _tocar(WidgetTester t, Finder f) async {
  await _esperar(t, f);
  await t.ensureVisible(f.first);
  await t.pump(const Duration(milliseconds: 300));
  await t.tap(f.first);
  await t.pump(const Duration(milliseconds: 300));
}

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets(
    'recargar desde la app contra TEST: QR, pago de prueba y saldo',
    (t) async {
      final cuenta =
          jsonDecode(await _pedir('/cuenta')) as Map<String, dynamic>;
      await t.pumpWidget(
        ProviderScope(
          retry: (_, _) => null,
          child: const AppAportaYa(inicial: '/ingreso'),
        ),
      );
      await _esperar(t, find.byKey(const Key('pantalla-de-ingreso')));
      if (find
          .byKey(const Key('campo-correo-de-ingreso'))
          .evaluate()
          .isNotEmpty) {
        await _tocar(t, find.text(TextosIdentidad.sesionUsarCelular));
      }
      await _esperar(t, find.text('+591'));
      final campos = find.byType(EditableText);
      await t.enterText(campos.at(0), cuenta['telefono'] as String);
      await t.enterText(campos.at(1), cuenta['clave'] as String);
      await t.pump(const Duration(milliseconds: 300));
      await _tocar(t, find.widgetWithText(InkWell, TextosIdentidad.ingresar));

      // CU-04: la app entra sin segundo factor; si el servidor lo pidiera, se responde con el TOTP real.
      final fin = DateTime.now().add(const Duration(seconds: 40));
      final billetera = find.text(TextosBilletera.recargar);
      while (billetera.evaluate().isEmpty &&
          find.byType(CampoOTP).evaluate().isEmpty &&
          DateTime.now().isBefore(fin)) {
        await t.pump(const Duration(milliseconds: 200));
      }
      if (find.byType(CampoOTP).evaluate().isNotEmpty) {
        await t.enterText(
          find.descendant(
            of: find.byType(CampoOTP),
            matching: find.byType(EditableText),
          ),
          await _pedir('/totp'),
        );
        await t.pump(const Duration(milliseconds: 500));
        if (find.text(TextosIdentidad.confirmarMfa).evaluate().isNotEmpty) {
          await t.tap(find.text(TextosIdentidad.confirmarMfa));
        }
      }
      await _esperar(t, billetera);
      for (var i = 0; i < 20; i++) {
        await t.pump(const Duration(milliseconds: 200));
      }
      if (find.text('Dejar el tutorial').evaluate().isNotEmpty) {
        await _tocar(t, find.text('Dejar el tutorial'));
        for (var i = 0; i < 10; i++) {
          await t.pump(const Duration(milliseconds: 200));
        }
      }
      await _foto(t, '1-inicio');
      await _tocar(t, find.text(TextosBilletera.recargar));
      await _esperar(t, find.text(TextosBilletera.montoARecargar));
      await _tocar(
        t,
        find.byWidgetPredicate(
          (w) =>
              w is Text && (w.data ?? '').replaceAll('\u00A0', ' ') == 'Bs 50',
        ),
      );
      await _tocar(t, find.text(TextosDeRecarga.verElCosto));
      await _esperar(t, find.text(TextosDeRecarga.aPagar));
      await _foto(t, '2-cotizacion');
      await _tocar(t, find.text(TextosBilletera.recargar).last);
      await _esperar(t, find.text(TextosBilletera.simularPago));
      await _foto(t, '3-qr');
      await _tocar(t, find.text(TextosBilletera.simularPago));
      await _esperar(
        t,
        find.text(TextosBilletera.volverALaBilletera),
        segundos: 60,
      );
      await _foto(t, '4-acreditada');
      await _tocar(t, find.text(TextosBilletera.volverALaBilletera));
      await t.pump(const Duration(seconds: 3));
      await _foto(t, '5-billetera');
    },
    timeout: const Timeout(Duration(minutes: 8)),
  );
}
