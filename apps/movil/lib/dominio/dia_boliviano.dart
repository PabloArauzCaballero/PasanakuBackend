/// El día y la hora de Bolivia (UTC-4, sin horario de verano), no los del teléfono: con el reloj
/// en otra zona, un pago de las 23:00 caía en otro día que en el extracto (CU-15).
library;

/// La hora de La Paz de [instante], como componentes de calendario y reloj.
DateTime enBolivia(DateTime instante) =>
    instante.toUtc().subtract(const Duration(hours: 4));

/// El día de Bolivia de [instante] (hoy, si no se dice), como fecha de calendario.
DateTime diaEnBolivia([DateTime? instante]) {
  final l = enBolivia(instante ?? DateTime.now());
  return DateTime(l.year, l.month, l.day);
}
