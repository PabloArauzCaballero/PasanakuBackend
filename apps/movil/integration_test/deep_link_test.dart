// F12.1 — URI de inicio y URL nativa con la app abierta.
// Estado de ejecución y límites: integration_test/LEEME.md.
//
// Nota: existe `apps/movil/test/widget/deep_link_test.dart`, que prueba
// `enlaces_profundos.dart` (la función pura que traduce el URI a ruta interna) sin
// SO real. Patrol comprueba la URI de inicio y la apertura nativa en caliente.
import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:patrol/patrol.dart';

import '_soporte.dart';

void main() {
  const codigoInicial =
      '12345678-1234-4234-8234-123456789abc.'
      '0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef';
  const codigoEnCaliente =
      '22345678-1234-4234-8234-123456789abc.'
      'fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210';

  patrolTest('01 URI de inicio abre la pantalla de unirse', ($) async {
    await arrancarApp($, inicial: 'aportaya://unirse/$codigoInicial');

    await $('Invitación al grupo').waitUntilVisible();
    await $('Ingresar').waitUntilVisible();
  });

  patrolTest('02 deep link con la app abierta navega sin reiniciar', ($) async {
    await arrancarApp($);
    await $('Crear mi cuenta').waitUntilVisible(); // la portada está viva

    await $.native.openUrl('aportaya://unirse/$codigoEnCaliente');
    // Mismo plazo de Patrol; si falla, dice si el enlace no llegó, llegó tarde o quedó tapado.
    await esperarVisibleConDiagnostico($, 'Invitación al grupo');
    await $('Ingresar').waitUntilVisible();
  });

  // DIAGNÓSTICO (rama claude/celular-deep-link-intermitente, NO va al arreglo): el mismo
  // enlace en caliente cinco veces en un solo arranque, para subir la tasa de reproducción
  // y ver si falla solo el primero (carrera con el arranque) o cualquiera.
  patrolTest('03 diag enlace en caliente repetido', ($) async {
    await arrancarApp($);
    await $('Crear mi cuenta').waitUntilVisible();
    final resultados = <String>[];
    for (var i = 0; i < 5; i++) {
      final codigo = '3234567$i-1234-4234-8234-123456789abc.${'ab' * 32}';
      final inicio = DateTime.now();
      debugPrint('[enlace-diag] test iteracion $i openUrl');
      await $.native.openUrl('aportaya://unirse/$codigo');
      try {
        await $('Invitación al grupo').waitUntilVisible();
        resultados.add('$i:ok:${DateTime.now().difference(inicio).inMilliseconds}ms');
      } on Object {
        resultados.add('$i:FALLA');
      }
      debugPrint('[enlace-diag] test iteracion ${resultados.last}');
      GoRouter.of($.tester.element(find.byType(Navigator).first)).go('/portada');
      await $('Crear mi cuenta').waitUntilVisible();
    }
    expect(
      resultados.where((r) => r.contains('FALLA')),
      isEmpty,
      reason: resultados.join(' '),
    );
  });
}
