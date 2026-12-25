/// Lo que el backend contestó al registrar el token de avisos de este dispositivo.
///
/// Tres resultados porque piden reacciones distintas:
/// - [registrado]: el backend ya puede mandar avisos a este dispositivo.
/// - [rechazado]: el backend dijo que no (4xx): reintentar igual no sirve.
/// - [fallaTransitoria]: el backend no contestó a tiempo o falló (5xx, sin red,
///   plazo vencido): se reintenta en la próxima sesión o al refrescarse el token.
enum ResultadoDeRegistro { registrado, rechazado, fallaTransitoria }

/// Avisarle al backend qué token de avisos (FCM) tiene este dispositivo.
///
/// Es un puerto aparte de `AvisosPush` para que el adaptador de Firebase se pruebe
/// contra un doble (regla 65). La implementación de producción es
/// `RegistroDeDispositivoNotificaciones`, sobre el cliente generado de
/// `PUT /notificaciones/canal-push`.
///
/// **El token es una credencial de envío**: nunca va a un log, a una traza ni a un
/// mensaje de error (regla 90.2.1).
abstract interface class RegistroDeDispositivo {
  Future<ResultadoDeRegistro> registrar({
    required String token,
    required String plataforma,
  });
}
