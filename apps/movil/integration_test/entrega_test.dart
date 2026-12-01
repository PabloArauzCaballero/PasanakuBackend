// F12.1 / M-01 — Cobrar mi turno: cuenta destino → entrega línea por línea → neto.
// Estado de ejecución y límites: integration_test/LEEME.md.
//
// La LECTURA del cobro (`GET /entregas/mi-cobro`) es un contrato PROPUESTO por EJEC-3 que el
// backend todavía no publica: hasta entonces este guion corre con el doble declarado
//   patrol test --target integration_test/entrega_test.dart \
//     --dart-define=COBRO_SIMULADO=correcto
// y verifica la pantalla, no el servicio `entregas` (regla 65). Los textos son los reales de
// `lib/pantallas/pasanaku/cobro/textos_del_cobro.dart` (antes buscaba textos inexistentes).
import 'package:patrol/patrol.dart';

import '_soporte.dart';

/// Un id sintético: con el doble encendido el grupo no se consulta.
const _grupoSintetico = 'c6900000-0000-4000-8000-0000000000f1';

void main() {
  patrolTest('cobrar mi turno muestra la cuenta, cada descuento y el neto', (
    $,
  ) async {
    await arrancarApp($, inicial: '/pasanaku/grupos/$_grupoSintetico/cobrar');

    await $('Cobrar mi turno').waitUntilVisible();
    await $('Dónde vas a cobrar').waitUntilVisible();
    await $('Lista para recibir').waitUntilVisible();

    await $('Pozo de tu turno').scrollTo();
    await $('Tu aporte de este periodo').waitUntilVisible();
    await $('Costo de la transferencia a tu banco').waitUntilVisible();
    await $('Neto').waitUntilVisible();
  });
}
