/// Cuánto dura una sesión abierta con credencial antes de volver a pedirla.
const topeDeSesion = Duration(hours: 8);

bool sesionVencida(
  DateTime? inicio,
  DateTime ahora, {
  Duration tope = topeDeSesion,
}) {
  if (inicio == null) return true;
  final transcurrido = ahora.difference(inicio);
  return transcurrido.isNegative || transcurrido >= tope;
}
