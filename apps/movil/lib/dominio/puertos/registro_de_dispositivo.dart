/// Lo que el backend contestó al registrar el token de avisos de este dispositivo.
///
/// Cuatro resultados porque piden reacciones distintas:
/// - [registrado]: el backend ya puede mandar avisos a este dispositivo.
/// - [rechazado]: el backend dijo que no (4xx): reintentar igual no sirve.
/// - [fallaTransitoria]: el backend no contestó a tiempo o falló (5xx, sin red,
///   plazo vencido): se reintenta en la próxima sesión o al refrescarse el token.
/// - [sinEndpoint]: todavía no existe dónde registrarlo (hueco declarado, ver
///   `infraestructura/registro_de_dispositivo_sin_endpoint.dart`).
enum ResultadoDeRegistro {
  registrado,
  rechazado,
  fallaTransitoria,
  sinEndpoint,
}

/// Avisarle al backend qué token de avisos (FCM) tiene este dispositivo.
///
/// Es un puerto aparte de `AvisosPush` porque el contrato del backend todavía no
/// existe: ningún OpenAPI de `servicios/*/src/main/resources/openapi/` publica un
/// alta de token, y el cliente generado de `notificaciones` sale de ese OpenAPI.
/// Aislarlo acá deja el adaptador de Firebase terminado y probado contra un doble
/// (regla 65) hasta que el endpoint real exista.
///
/// **El token es una credencial de envío**: nunca va a un log, a una traza ni a un
/// mensaje de error (regla 90.2.1).
abstract interface class RegistroDeDispositivo {
  Future<ResultadoDeRegistro> registrar({
    required String token,
    required String plataforma,
  });
}
