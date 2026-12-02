import 'dominio/mi_cobro.dart';
import 'dominio/puerto_del_cobro.dart';

/// Textos de «Cobrar mi turno» (M-01). Sin jerga contable: la persona ve «pozo»,
/// «descuentos» y «te llega», no «bolsa bruta» ni «deducción».
abstract final class TextosDelCobro {
  static const titulo = 'Cobrar mi turno';
  static const accionDesdeElGrupo = 'Cobrar mi turno';
  static const cargando = 'Buscando tu cobro';

  static const sinTurnoTitulo = 'Todavía no hay turnos';
  static const sinTurno =
      'Tu turno aparece cuando el grupo tenga su orden de cobro. '
      'Mientras tanto, dejá lista la cuenta donde vas a cobrar.';

  static String tuTurno(int n) => 'Tu turno es el $n';

  // Cuenta destino.
  static const tuCuenta = 'Dónde vas a cobrar';
  static const sinCuentaTitulo = 'Todavía no tenés una cuenta para cobrar';
  static const sinCuenta =
      'Registrá una cuenta a tu nombre. Te depositamos ahí el pozo de tu turno.';
  static const pendiente = 'Falta confirmar que la cuenta es tuya';
  static const pendienteDetalle =
      'Confirmalo para que podamos depositarte. Después hay una espera de seguridad.';
  static const confirmarTitularidad = 'Confirmar que la cuenta es mía';
  static const rechazada = 'No pudimos validar esa cuenta';
  static const rechazadaDetalle =
      'Registrá otra cuenta a tu nombre para poder cobrar.';
  static const disponible = 'Lista para recibir';
  static const enEspera = 'Espera de seguridad';
  static const esperaPorque =
      'Cuando una cuenta se registra o se cambia, esperamos antes de depositar. '
      'Así, si alguien toma tu cuenta, tenés tiempo de enterarte.';
  static const disponibleDesde = 'Va a poder recibir desde';

  // Formulario.
  static const tipo = 'Tipo de cuenta';
  static String tipoTexto(TipoDeCuenta t) => switch (t) {
    TipoDeCuenta.ahorro => 'Caja de ahorro',
    TipoDeCuenta.corriente => 'Cuenta corriente',
    TipoDeCuenta.billetera => 'Billetera móvil',
  };
  static const banco = 'Banco o billetera';
  static const bancoEjemplo = 'Ej.: el nombre de tu banco';
  static const numero = 'Número de cuenta';
  static const numeroAyuda =
      'Solo vemos los últimos 4 dígitos después de guardarla.';
  static const titular = 'Nombre del titular';
  static const titularAyuda =
      'Tiene que ser el tuyo, como figura en tu carnet.';
  static const documento = 'Carnet del titular';
  static const moneda = 'Moneda de la cuenta';
  static const monedaBob = 'Bolivianos (Bs)';
  static const monedaUsd = 'Dólares (US\$)';
  static const guardarCuenta = 'Guardar cuenta';
  static const falta = 'Completá este dato.';
  static const numeroCorto = 'El número tiene que tener al menos 6 dígitos.';
  static const bloqueoGuardando = 'Guardando la cuenta…';

  // Entrega.
  static const tuEntrega = 'Tu entrega';
  static String sinEntrega(int n) =>
      'Cuando llegue el turno $n, acá vas a ver cuánto te llega y cada descuento.';
  static const pozo = 'Pozo de tu turno';
  static const descuentos = 'Descuentos';
  static const sinDescuentos = 'Sin descuentos: te llega el pozo entero.';
  static String programadaPara(String fecha) => 'Programada para el $fecha';

  static const pasos = ['Programada', 'Autorizada', 'Depositando', 'Entregada'];

  static String desvioTitulo(DesvioDeEntrega d) => switch (d) {
    DesvioDeEntrega.faltaPlata => 'Falta completar el pozo',
    DesvioDeEntrega.enRevision => 'Tu entrega está en revisión',
    DesvioDeEntrega.rechazada => 'Rechazaste esta entrega',
    DesvioDeEntrega.anulada => 'Esta entrega se anuló',
    DesvioDeEntrega.reversada => 'Esta entrega se revirtió',
  };

  static String desvioDetalle(DesvioDeEntrega d) => switch (d) {
    DesvioDeEntrega.faltaPlata =>
      'Algún aporte del periodo no llegó. El fondo del grupo lo cubre y te avisamos apenas se libere.',
    DesvioDeEntrega.enRevision =>
      'Estamos revisando un dato antes de depositarte. No tenés que hacer nada; te avisamos.',
    DesvioDeEntrega.rechazada =>
      'Si no fue tu intención, escribinos desde Ayuda y lo revisamos.',
    DesvioDeEntrega.anulada || DesvioDeEntrega.reversada =>
      'Si tenés dudas, escribinos desde Ayuda con la referencia de tu entrega.',
  };

  static const netoCero =
      'Los descuentos cubren todo el pozo, así que esta vez no te llega dinero. '
      'Cada descuento está detallado arriba.';
}
