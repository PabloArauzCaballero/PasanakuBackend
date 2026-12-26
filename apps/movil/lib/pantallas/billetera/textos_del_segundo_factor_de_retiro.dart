import 'package:aportaya_diseno/atomos/fecha.dart';

/// Lo que cambia en el paso del código según qué se confirma: un retiro o un pago.
class TextosDeLoQueSeConfirma {
  const TextosDeLoQueSeConfirma({
    required this.titulo,
    required this.explicacionMensaje,
    required this.explicacionGenerica,
    required this.confirmar,
    required this.cambiar,
    required this.codigoVencido,
    required this.codigoAgotado,
    required this.sinFactor,
    required this.factorEnEspera,
  });

  final String titulo;
  final String explicacionMensaje;
  final String explicacionGenerica;
  final String confirmar;
  final String cambiar;
  final String codigoVencido;
  final String codigoAgotado;
  final String sinFactor;
  final String factorEnEspera;

  static const retiro = TextosDeLoQueSeConfirma(
    titulo: TextosSegundoFactorDeRetiro.tituloSegundoFactor,
    explicacionMensaje: TextosSegundoFactorDeRetiro.explicacionCodigoMensaje,
    explicacionGenerica: TextosSegundoFactorDeRetiro.explicacionCodigoGenerica,
    confirmar: TextosSegundoFactorDeRetiro.confirmarYRetirar,
    cambiar: TextosSegundoFactorDeRetiro.cambiarMontoOCuenta,
    codigoVencido: TextosSegundoFactorDeRetiro.codigoVencido,
    codigoAgotado: TextosSegundoFactorDeRetiro.detalleCodigoAgotado,
    sinFactor: TextosSegundoFactorDeRetiro.detalleSinFactor,
    factorEnEspera: TextosSegundoFactorDeRetiro.detalleFactorEnEspera,
  );

  static const pago = TextosDeLoQueSeConfirma(
    titulo: 'Confirmá este pago',
    explicacionMensaje:
        'Te mandamos un código de 6 números. Escribilo para confirmar este pago.',
    explicacionGenerica:
        'Escribí el código de 6 números de tu segundo factor para confirmar este pago.',
    confirmar: 'Confirmar y pagar',
    cambiar: 'Volver sin pagar',
    codigoVencido: 'El código venció. Pedí uno nuevo para seguir con el pago.',
    codigoAgotado: 'Ya se usó o venció. Pedí uno nuevo; todavía no pagaste.',
    sinFactor:
        'Para pagar necesitamos confirmar que sos vos. Activalo y volvé a escanear el QR.',
    factorEnEspera:
        'Por seguridad, los pagos se habilitan pasado un plazo después de cambiar tu segundo factor. Probá más tarde.',
  );

  static const transferencia = TextosDeLoQueSeConfirma(
    titulo: 'Confirmá esta transferencia',
    explicacionMensaje:
        'Te mandamos un código de 6 números. Escribilo para confirmar esta transferencia.',
    explicacionGenerica:
        'Escribí el código de 6 números de tu segundo factor para confirmar esta transferencia.',
    confirmar: 'Confirmar y transferir',
    cambiar: 'Volver sin transferir',
    codigoVencido: 'El código venció. Pedí uno nuevo para seguir.',
    codigoAgotado:
        'Ya se usó o venció. Pedí uno nuevo; todavía no transferiste.',
    sinFactor:
        'Para transferir necesitamos confirmar que sos vos. Activalo y volvé: no perdés lo que elegiste.',
    factorEnEspera:
        'Por seguridad, las transferencias se habilitan pasado un plazo después de cambiar tu segundo factor. Probá más tarde.',
  );

  static const compra = TextosDeLoQueSeConfirma(
    titulo: 'Confirmá esta compra',
    explicacionMensaje:
        'Te mandamos un código de 6 números. Escribilo para confirmar esta compra.',
    explicacionGenerica:
        'Escribí el código de 6 números de tu segundo factor para confirmar esta compra.',
    confirmar: 'Confirmar y comprar',
    cambiar: 'Volver sin comprar',
    codigoVencido: 'El código venció. Pedí uno nuevo para seguir.',
    codigoAgotado: 'Ya se usó o venció. Pedí uno nuevo; todavía no compraste.',
    sinFactor:
        'Para comprar necesitamos confirmar que sos vos. Activalo y volvé: no perdés lo que elegiste.',
    factorEnEspera:
        'Por seguridad, las compras se habilitan pasado un plazo después de cambiar tu segundo factor. Probá más tarde.',
  );

  static const cuota = TextosDeLoQueSeConfirma(
    titulo: 'Confirmá el pago de tu cuota',
    explicacionMensaje:
        'Te mandamos un código de 6 números. Escribilo para pagar tu cuota.',
    explicacionGenerica:
        'Escribí el código de 6 números de tu segundo factor para pagar tu cuota.',
    confirmar: 'Confirmar y pagar',
    cambiar: 'Volver sin pagar',
    codigoVencido: 'El código venció. Pedí uno nuevo para seguir.',
    codigoAgotado: 'Ya se usó o venció. Pedí uno nuevo; todavía no pagaste.',
    sinFactor:
        'Para pagar necesitamos confirmar que sos vos. Activalo y volvé a tu cuota.',
    factorEnEspera:
        'Por seguridad, los pagos se habilitan pasado un plazo después de cambiar tu segundo factor. Probá más tarde.',
  );

  static const cuentaDestino = TextosDeLoQueSeConfirma(
    titulo: 'Confirmá dónde vas a cobrar',
    explicacionMensaje:
        'Te mandamos un código de 6 números. Escribilo para usar esta cuenta.',
    explicacionGenerica:
        'Escribí el código de 6 números de tu segundo factor para usar esta cuenta.',
    confirmar: 'Confirmar esta cuenta',
    cambiar: 'Volver sin guardar',
    codigoVencido: 'El código venció. Pedí uno nuevo para seguir.',
    codigoAgotado: 'Ya se usó o venció. Pedí uno nuevo; tu cuenta no cambió.',
    sinFactor:
        'Para elegir dónde cobrás necesitamos confirmar que sos vos. Activalo y volvé: no perdés lo que escribiste.',
    factorEnEspera:
        'Por seguridad, la cuenta donde cobrás se puede cambiar pasado un plazo después de cambiar tu segundo factor. Probá más tarde.',
  );
}

/// Los textos del segundo factor de un retiro (CU-11).
abstract final class TextosSegundoFactorDeRetiro {
  // Segundo factor del retiro (dec11 lote8): el código se pide DESPUÉS de abrir el desafío ligado a este retiro.
  static const tituloSegundoFactor = 'Confirmá este retiro';
  static const abriendoSegundoFactor = 'Preparando tu código…';
  static const explicacionCodigoApp =
      'Abrí tu app de autenticación y escribí el código de 6 números que muestra ahora.';
  static const explicacionCodigoMensaje =
      'Te mandamos un código de 6 números. Escribilo para confirmar este retiro.';
  static const explicacionCodigoGenerica =
      'Escribí el código de 6 números de tu segundo factor para confirmar este retiro.';
  static const confirmarYRetirar = 'Confirmar y retirar';
  static const verificandoElCodigo = 'Verificando tu código…';
  static const reintentarRetiro = 'Reintentar el retiro';
  static const reintentarRetiroDetalle =
      'Tu código ya se verificó, pero no sabemos si el retiro llegó. Reintentá: no se repite aunque ya se haya enviado.';
  static const cambiarMontoOCuenta = 'Cambiar monto o cuenta';
  static const reenviarCodigo = 'Reenviar código';
  static String reenviarEn(int segundos) =>
      'Podés pedir otro código en $segundos s';
  static String venceEn(int segundos) {
    final m = segundos ~/ 60;
    final s = (segundos % 60).toString().padLeft(2, '0');
    return 'El código vence en $m:$s';
  }

  static const codigoVencido =
      'El código venció. Pedí uno nuevo para seguir con el retiro.';
  static const pedirOtroCodigo = 'Pedir otro código';

  static const tituloCodigoIncorrecto = 'Ese código no es el correcto';
  static const detalleCodigoIncorrecto =
      'Cada código sirve para un solo intento. Pedí uno nuevo y revisá que sea el de tu segundo factor.';
  static const tituloCodigoAgotado = 'Ese código ya no sirve';
  static const detalleCodigoAgotado =
      'Ya se usó o venció. Pedí uno nuevo; tu monto y tu cuenta se mantienen.';
  static const tituloDemasiadosIntentos = 'Demasiados intentos';
  static const detalleDemasiadosIntentos =
      'Por seguridad, esperá unos minutos antes de pedir otro código.';
  static const tituloSinConexionCodigo = 'Sin conexión';
  static const detalleSinConexionCodigo =
      'No pudimos confirmar tu código. Cuando vuelva la señal, probá de nuevo; si no avanza, pedí un código nuevo.';
  static const tituloSinFactor = 'Todavía no activaste tu segundo factor';
  static const detalleSinFactor =
      'Para retirar plata necesitamos confirmar que sos vos. Activalo y volvé: tu monto no se pierde.';
  static const activarSegundoFactor = 'Activar mi segundo factor';
  static const tituloFactorEnEspera = 'Tu segundo factor se activó hace poco';
  static const detalleFactorEnEspera =
      'Por seguridad, los retiros se habilitan pasado un plazo después de cambiar tu segundo factor. Probá más tarde.';
  static String habilitadoDesde(DateTime cuando) =>
      'Por seguridad hay que esperar después de cambiar tu segundo factor. Vas a poder confirmar desde el ${Fecha.formatear(cuando.toIso8601String())}.';
  static const tituloSinCodigo = 'Todavía no se hizo nada';
  static String detalleSinCodigo(DateTime? desde) =>
      'Ahora no podemos mandarte el código por correo. '
      '${desde == null ? 'Pedí otro en un rato' : 'Podés pedir otro desde el ${Fecha.formatear(desde.toIso8601String())}'}. '
      'Con un autenticador en tu teléfono no hace falta esperar.';
  static const activarAutenticador = 'Activar mi autenticador';
  static const tituloNoSePudoConfirmar = 'No pudimos confirmar tu código';
  static const detalleNoSePudoConfirmar =
      'Probá de nuevo en un momento. Si sigue igual, escribinos desde Ayuda.';
}
