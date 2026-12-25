// F12.1 — Entrar al grupo → Mi aporte → pagar con saldo → ver el movimiento.
// Estado de ejecución y límites: integration_test/LEEME.md.

import '_soporte.dart';

void main() {
  recorrido('pagar mi aporte con saldo de billetera', ($) async {
    await arrancarApp($);

    await $(
      'Grupos',
    ).tap(); // rama /pasanaku de la tab bar (navegacion/shell.dart)
    await $('Mi aporte').tap();
    await $('Pagar con saldo').tap();
    await $('Confirmar').tap();

    await $('Aporte registrado').waitUntilVisible();
    await $('Ver en mis movimientos').tap();
    await $('Aporte').waitUntilVisible();
  });
}
