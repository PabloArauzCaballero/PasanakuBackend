/// Textos de «esperando la primera cuota» (M-04, R-GRP-20). Se nombra a quién falta por su
/// cupo y su nombre; nunca se muestran montos de otros integrantes.
abstract final class TextosPrimeraCuota {
  static String titulo(int faltan, int total) => faltan == 1
      ? 'Esperando la primera cuota: falta 1 de $total'
      : 'Esperando la primera cuota: faltan $faltan de $total';
  static const detalle =
      'El sorteo se hace con la plata ya cobrada. Cuando todos paguen su primera '
      'cuota, vas a poder sortear.';
  static const quienFalta = 'Falta que pague:';
  static String cupo(int numero, String nombre) => 'Cupo $numero · $nombre';
  static const motivoBloqueo = 'Faltan primeras cuotas por acreditarse';
  static const revisarDeNuevo = 'Volver a revisar';
}
