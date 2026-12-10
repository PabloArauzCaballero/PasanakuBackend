/// Textos del segundo factor del retiro (dec11 lote8, es-BO con voseo): el código se pide DESPUÉS de abrir el
/// desafío ligado a este retiro. Ninguno trae un código ni una evidencia.
abstract final class TextosRetiro {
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
  static const tituloNoSePudoConfirmar = 'No pudimos confirmar tu código';
  static const detalleNoSePudoConfirmar =
      'Probá de nuevo en un momento. Si sigue igual, escribinos desde Ayuda.';
}
