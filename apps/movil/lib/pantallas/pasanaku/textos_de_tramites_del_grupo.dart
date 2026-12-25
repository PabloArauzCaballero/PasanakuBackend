/// La entrada de los trámites del grupo (`IntroDePantalla`, ADR-053), el motivo de cada
/// botón apagado y las etiquetas legibles de los estados que devuelve el servidor (antes
/// se pintaban crudos: «DEUDORA», «Estado: PENDIENTE»).
abstract final class TextosDeTramitesDelGrupo {
  static const motivoCorto = 'Contá por qué con al menos 10 caracteres.';

  static const retiroTitulo = 'Pedir tu retiro del grupo';
  static const retiroExplicacion =
      'Al pedirlo se calcula cómo quedás con el grupo: a tu favor, con deuda o en cero.';

  static const retiroConfirmarTitulo = '¿Pedir tu retiro?';
  static const retiroConfirmarBoton = 'Sí, pedir el retiro';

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
  static const volverAPedirlo = 'Ya la pagué, volver a pedirlo';
  static const verQueMeCorresponde = 'Ver lo que te toca';

  static String posicionDeRetiro(String posicion) => switch (posicion) {
    'ACREEDORA' => 'A tu favor',
    'DEUDORA' => 'Con deuda',
    _ => 'En cero',
  };
}
