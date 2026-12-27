/// Textos de una operación que quedó sin respuesta (H7.S1.M4). Solo afirman lo que dijo el
/// servidor: se hizo, no se hizo, o todavía no se sabe.
abstract final class TextosDeDuda {
  static const comprobando = 'Comprobando tu operación anterior';
  static const salio = 'Tu operación anterior sí se hizo';
  static String salioDetalle(String? importe) =>
      '${importe == null ? 'Ya figura' : 'Fue por $importe y ya figura'} en tus movimientos. No hace falta repetirla.';
  static const noSalio = 'Tu operación anterior no se hizo';
  static String noSalioDetalle(String? importe) =>
      '${importe == null ? 'No' : 'Era por $importe y no'} se movió plata. Ya podés seguir.';
  static const sinConfirmar = 'Tu operación anterior quedó sin confirmar';
  static String sinConfirmarDetalle(String? importe) =>
      '${importe == null ? 'No' : 'Era por $importe y no'} se movió plata. Si todavía la querés hacer, empezala de nuevo y confirmala con tu código.';
  static const sinSaber = 'Todavía no sabemos si tu operación anterior se hizo';
  static String sinSaberDetalle(String? importe) =>
      '${importe == null ? '' : 'Es por $importe. '}Hasta comprobarlo no te dejamos mover más plata, para no cobrarte dos veces.';
  static const sinSaberHaceMucho =
      'Mirá tus movimientos: si no figura, podés seguir.';
  static const comprobarDeNuevo = 'Comprobar de nuevo';
  static const verMovimientos = 'Ver mis movimientos';
  static const seguir = 'Seguir';
  static const yaLosMire = 'Ya los miré, seguir';

  static const transferenciaEnDuda = 'No sabemos si la transferencia salió';
  static const transferenciaEnDudaDetalle =
      'Se cortó la conexión. Comprobala acá: es la misma transferencia, no se manda dos veces.';
  static const retiroEnDuda = 'No sabemos si el retiro se pidió';
  static const retiroEnDudaDetalle =
      'Se cortó la conexión. Volvé a intentar acá: es el mismo retiro, no se pide dos veces.';
  static const comprobarTransferencia = 'Comprobar la transferencia';
}
