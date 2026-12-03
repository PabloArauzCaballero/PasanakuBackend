// F12.1 / M-01 — Cobrar mi turno: cuenta destino → entrega línea por línea → neto.
// Estado de ejecución y límites: integration_test/LEEME.md.
//
// La lectura es `GET /entregas/mi-cobro` de entregas.yaml 2.4.0 (cliente generado). Este guion
// corre con el DOBLE declarado, que responde con esa forma real y datos sintéticos:
//   patrol test --target integration_test/entrega_test.dart \
//     --dart-define=COBRO_SIMULADO=correcto
// y verifica la pantalla, no el servicio `entregas` (regla 65). Los textos son los reales de
// `lib/pantallas/pasanaku/cobro/textos_del_cobro.dart`. Desde R3-17 la ruta exige identidad
// verificada: con una sesión que la requiere, el enrutador manda a `/identidad/requerida`.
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
    // 2.4.0 manda el turno sin número: no se inventa cuál.
    await $('Tenés turno asignado').waitUntilVisible();
    await $('Dónde vas a cobrar').waitUntilVisible();
    // Solo con `disponible == true` del servidor (el doble lo responde así en `correcto`).
    await $('Lista para recibir').waitUntilVisible();

    await $('Pozo de tu turno').scrollTo();
    await $('Tu aporte de este periodo').waitUntilVisible();
    await $('Costo de la transferencia a tu banco').waitUntilVisible();
    await $('Neto').waitUntilVisible();
  });
}
