/// El día de hoy en Bolivia, que es el que cuenta el servidor: con el del teléfono, quien está
/// más al este pedía un extracto hasta mañana y se lo rechazaban.
DateTime hoyEnLaPaz(DateTime ahora) {
  final laPaz = ahora.toUtc().subtract(const Duration(hours: 4));
  return DateTime(laPaz.year, laPaz.month, laPaz.day);
}
