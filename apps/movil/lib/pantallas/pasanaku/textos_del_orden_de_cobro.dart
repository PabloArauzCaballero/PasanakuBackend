/// Textos del orden de cobro y de «Mi calificación» (CU-137, ADR-059, contrato grupos
/// 2.0.0). El orden lo fija el servidor al iniciar el grupo con la calificación de cada
/// integrante; la app solo lo explica. Nunca se muestra el puntaje de otra persona.
abstract final class TextosDelOrdenDeCobro {
  static const titulo = 'Orden de cobro';

  /// `OrdenDeCobro.criterio = CALIFICACION`. Decisión P-19 de Pablo (2026-12-02), tal como
  /// la implementa EJEC-11 (`OrdenPorCalificacion`, `DesempateSorteado`): quien tiene
  /// historial va por su calificación; entre quienes no lo tienen decide un sorteo
  /// verificable (ni la fecha de ingreso ni el cupo); el empate entre quienes sí tienen
  /// historial sigue por fecha de ingreso (ambigüedad A8 de EJEC-11, sin decidir).
  /// No se le promete a nadie una posición: se explica la regla.
  static const porCalificacion =
      'Se fijó al iniciar el grupo con la calificación de cada integrante: cobra '
      'primero quien tiene mejor calificación. Quien todavía no tiene historial no '
      'compite con un puntaje: su lugar salió de un sorteo verificable, después de '
      'quienes ya tienen historial. Si dos con historial quedan iguales, va primero '
      'quien entró antes al grupo.';

  /// Grupos ordenados antes del 2026-12-02 con el método anterior: conservan su orden.
  static const metodoAnterior =
      'Este orden se fijó con las reglas anteriores a diciembre de 2026 y se conserva '
      'tal cual.';

  static const inamovible = 'Una vez iniciado el grupo, el orden ya no cambia.';
  static String fijadoEl(String fecha) => 'Fijado el $fecha.';
  static String etiquetaDeFila(int turno, String nombre, bool soyYo) =>
      'Turno $turno, $nombre${soyYo ? ', sos vos' : ''}';
  static const sinNombre = 'Integrante';

  // Mi calificación
  static const miCalificacion = 'Mi calificación';
  static const soloVos =
      'Solo vos ves tu calificación. Los demás ven el orden, nunca los puntajes.';
  static String miTurno(int turno) => 'Tu turno: $turno';

  /// P-19: sin historial, el lugar entre quienes tampoco lo tienen sale de un sorteo
  /// verificable. No se promete una posición («vas al final» lo hacía).
  static const sinHistorial =
      'Todavía no tenés historial de pagos en AportaYa. Tu lugar entre quienes '
      'tampoco lo tienen salió de un sorteo verificable. No es una sanción: tu '
      'calificación se arma aportando a tiempo.';
  static const calificacionAlIniciar = 'Tu calificación al iniciar el grupo';
  static const queLaExplica = 'Qué la explica';

  /// Los factores del modelo v1 vigente, con el nombre que les da la semilla
  /// `sql/60_semillas/16-reputacion-y-scoring.sql` (tabla `peso_factor`). Un código
  /// que no esté acá se nombra genérico: no se inventa qué significa.
  static String factor(String codigo) => switch (codigo) {
    'PUNTUALIDAD_DE_APORTE' => 'Aportes pagados a tiempo',
    'CICLOS_COMPLETADOS' => 'Ciclos terminados sin incumplir',
    'ANTIGUEDAD_EN_PLATAFORMA' => 'Antigüedad con la cuenta verificada',
    'COMPORTAMIENTO_COMO_ORGANIZADOR' => 'Desempeño como organizador',
    'MORA_ACUMULADA' => 'Días de mora',
    'INCUMPLIMIENTOS_DECLARADOS' => 'Incumplimientos firmes',
    _ => 'Otro factor del modelo',
  };

  /// `"612.40"` → `"612,40"`; `"-12.50"` → `"−12,50"`; `"30.00"` → `"+30,00"`.
  static String cifra(String valor, {bool conSigno = false}) {
    final negativo = valor.startsWith('-');
    final cuerpo = (negativo ? valor.substring(1) : valor).replaceAll('.', ',');
    if (negativo) return '−$cuerpo';
    return conSigno ? '+$cuerpo' : cuerpo;
  }
}
