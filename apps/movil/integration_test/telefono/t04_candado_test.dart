// Filas: alta-atlas-sesion-premium H10.S2.M4 · dec3-alta-atlas H1.S1.M6 · rediseno-bancario H6.S4.M6.
// CA: frío con sesión → candado; desbloquear; salir 30 s → sin candado; salir 70 s → candado; quieta 5 min → candado.
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '_telefono.dart';

bool _candado() =>
    find.byKey(const ValueKey('capa-bloqueo-fundido')).evaluate().isNotEmpty;

Future<void> _mirar(
  WidgetTester t,
  Fila f,
  String paso, {
  required bool esperado,
}) async {
  for (var i = 0; i < 12; i++) {
    await t.pump(const Duration(milliseconds: 250));
  }
  final visto = _candado();
  f.paso(paso, detalle: 'candado=$visto esperado=$esperado');
  if (visto != esperado) f.falla('$paso: candado=$visto, esperado=$esperado');
  await f.captura(t, paso);
}

void main() {
  recorrido(
    'candado de la app: frío, 30 s, 70 s y 5 min quieta',
    [
      'alta-atlas-sesion-premium/H10.S2.M4',
      'dec3-alta-atlas/H1.S1.M6',
      'rediseno-bancario/H6.S4.M6',
    ],
    (t, filas) async {
      final f = filas.first;
      await entrar(t);
      // Arranque en frío dentro del proceso: árbol nuevo (estado de candado y de sesión nuevos; la sesión
      // viene del almacén seguro real). Cerrar el proceso mataría la prueba; se declara en el veredicto.
      f.paso(
        'arranque-en-frio',
        detalle: 'remontaje del árbol, no proceso nuevo',
      );
      // Desmontar antes de montar: con los mismos tipos de widget, pumpWidget reutiliza los elementos y el
      // estado sobrevive (no habría arranque en frío). Así la sesión se rehidrata del almacén seguro.
      await t.pumpWidget(const SizedBox.shrink());
      await t.pump();
      await montar(t);
      await _mirar(t, f, '1-frio-con-sesion', esperado: true);
      await exigirManos(
        t,
        f,
        'Desbloqueá con biometría o PIN. Tocá «Listo» cuando veas la billetera.',
      );
      await _mirar(t, f, '2-desbloqueada', esperado: false);
      await exigirManos(
        t,
        f,
        'Mandá la app a segundo plano 30 segundos (cronometralos) y volvé. Tocá «Listo» al volver.',
      );
      await _mirar(t, f, '3-salir-30s', esperado: false);
      await exigirManos(
        t,
        f,
        'Mandá la app a segundo plano 70 segundos y volvé. Tocá «Listo» al volver.',
      );
      await _mirar(t, f, '4-salir-70s', esperado: true);
      await exigirManos(
        t,
        f,
        'Desbloqueá y dejá la app quieta, en primer plano, 5 minutos sin tocar. Tocá «Listo» pasados los 5 min.',
      );
      await _mirar(t, f, '5-quieta-5min', esperado: true);
      for (final o in filas.skip(1)) {
        o.paso('comparte-recorrido-con', detalle: f.id);
      }
    },
  );
}
