/// La entrada de los trámites del grupo (`IntroDePantalla`, ADR-053), el motivo de cada
/// botón apagado y las etiquetas legibles de los estados que devuelve el servidor (antes
/// se pintaban crudos: «DEUDORA», «Estado: PENDIENTE»).
abstract final class TextosDeTramitesDelGrupo {
  static const motivoCorto = 'Contá por qué con al menos 10 caracteres.';

  static const retiroTitulo = 'Pedir tu retiro del grupo';
  static const retiroExplicacion =
      'Tu cupo queda libre y tu turno se pierde. Mirá abajo cómo quedarías antes de confirmar.';

  static const retiroConsecuencia =
      'Tu cupo queda libre y tu turno se pierde. No se puede deshacer.';

  static const retiroConfirmarTitulo = '¿Pedir tu retiro?';
  static const retiroConfirmarBoton = 'Sí, pedir el retiro';

  // Cómo quedaría, antes de confirmar (CU-65).
  static const siTeRetirasAhora = 'Si te retirás ahora';
  static const calculando = 'Calculando cómo quedarías';
  static const noSePudoCalcular = 'No pudimos calcular cómo quedarías';
  static const noSePidio = 'No pedimos tu retiro';
  static const primeroLaCuenta =
      'Primero tenemos que poder mostrarte cómo quedarías.';
  static String teDevolvemos(String importe, {required bool exacto}) =>
      exacto ? importe : 'Hasta $importe';
  static const nadaQueDevolver =
      'No debés nada y no queda nada por devolverte.';
  static const devolucionSinArrancar =
      'Es lo que aportaste. El grupo todavía no arrancó, así que se te devuelve completo.';
  static String devolucionAlCierre(String? desde) =>
      'Es lo que aportaste. Se te devuelve a tu saldo cuando el grupo termine'
      '${desde == null ? '' : ', previsto para el $desde; si alguien se atrasa, se corre'}. '
      'El importe final puede ser menor, nunca mayor.';

  // No se sale debiendo una cuota vencida (CU-65, AP-CU65-06).
  static const cuotaVencidaTitulo = 'Primero pagá tu cuota vencida';
  static String cuotaVencidaDetalle(String? importe) => importe == null
      ? 'Tenés una cuota vencida en este grupo. Cuando la pagues, vas a poder pedir tu retiro.'
      : 'Debés $importe en este grupo. Cuando lo pagues, vas a poder pedir tu retiro.';
  static const yaCobroTitulo = 'Todavía no podés salir del grupo';
  static String yaCobroDetalle(String? importe) =>
      'Ya cobraste tu turno y el grupo cuenta con lo que te falta aportar'
      '${importe == null ? '' : ': $importe'}. Vas a poder salir cuando lo completes.';
  static const hablarConSoporte = 'Hablar con soporte';
  static const siguesEnElGrupo =
      'Por ahora seguís en el grupo, con tu cupo y tu turno.';
  static const yaLaPague = 'Ya la pagué, volver a pedirlo';
  static const yaLoComplete = 'Ya lo completé, volver a pedirlo';
  static const verQueMeCorresponde = 'Ver lo que te toca';

  static const aTuFavor = 'A tu favor';
  static const conDeuda = 'Con deuda';
  static const enCero = 'En cero';
}
