/// Los textos de recuperar la clave (CU-09 §4-§5). El pedido nunca afirma que la cuenta
/// existe ni que el correo salió: el servidor tampoco lo dice.
abstract final class TextosDeClaveOlvidada {
  static const cabecera = 'Recuperar el acceso';

  static const quienTitulo = 'Te mandamos un código';
  static const quienExplicacion =
      'Decinos con qué celular o correo abriste tu cuenta. El código llega al '
      'correo que confirmaste, si ya habías entrado desde este teléfono.';
  static const usarCorreo = 'Usar mi correo';
  static const usarCelular = 'Usar mi celular';
  static const pedirCodigo = 'Pedir el código';
  static const pidiendo = 'Pidiendo el código…';
  static const quienBloqueo = 'Completá tu celular o tu correo.';

  static const codigoTitulo = 'Revisá tu correo';
  static String codigoExplicacion(int minutos) =>
      'Si ese dato tiene una cuenta y ya habías entrado desde este teléfono, te '
      'llega un código de 8 dígitos. Mirá también en Spam. Sirve por $minutos '
      'minutos.';
  static const codigo = 'Código de 8 dígitos';
  static const codigoAyuda = 'Son 8 números. Podés pegarlo.';
  static const codigoEjemplo = '12345678';
  static const claveNueva = 'Contraseña nueva';
  static const claveRepetida = 'Repetí la contraseña nueva';
  static const cambiar = 'Cambiar mi contraseña';
  static const cambiando = 'Cambiando tu contraseña…';
  static const codigoBloqueo =
      'Escribí el código y la contraseña nueva dos veces.';
  static const reenviar = 'Pedir otro código';
  static const reenviarEn = 'Podés pedir otro código en';
  static const reenviado =
      'Pedimos otro código. Usá el último correo que te llegue.';
  static const otroDato = 'Usar otro celular o correo';
  static const sinCorreo =
      '¿Es un teléfono nuevo, reinstalaste la app o ya no tenés ese correo? Por '
      'seguridad no te va a llegar el código.';
  static const conAyuda = 'Recuperar con ayuda';

  static const listaTitulo = 'Tu contraseña cambió';
  static const listaExplicacion =
      'Cerramos tu cuenta en todos los teléfonos. Entrá con la contraseña nueva.';
  static const esperaTitulo = 'Salidas de dinero en pausa por seguridad';
  static String esperaDetalle(String cuando) =>
      'Vas a poder retirar, transferir, pagar con QR y comprar desde el $cuando. '
      'Mientras tanto podés recargar y pagar tus cuotas.';
  static const irAIngresar = 'Ingresar';
}
