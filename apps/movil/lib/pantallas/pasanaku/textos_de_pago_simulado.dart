/// EJEC-18 · textos del aviso de pago SIMULADO (solo entornos de prueba). Archivo propio
/// para no tocar `textos.dart`, que comparten otros carriles.
library;

class TextosDePagoSimulado {
  static const rotulo = 'Entorno de prueba: pago simulado';
  static const explicacion =
      'Acá no hay banco: la orden de este pago está en la pasarela de prueba. '
      'Podés simular que la pasarela avisa que el pago llegó.';
  static const boton = 'Simular pago recibido';
  static const esperandoAviso = 'La pasarela todavía no avisó este pago.';
  static const confirmado =
      'La pasarela (de prueba) confirmó el pago y el servidor verificó el aviso.';
  static const descartado =
      'El aviso llegó, pero el servidor lo rechazó: el pago no quedó confirmado. '
      'Revisalo desde el backoffice.';
  static const noSePudoLeer =
      'No pudimos ver si este pago se puede simular. Probá de nuevo.';
  static const noSePudoSimular =
      'No pudimos simular el aviso. Tu pago sigue como estaba; probá de nuevo.';
  static const reintentar = 'Probar de nuevo';
}
