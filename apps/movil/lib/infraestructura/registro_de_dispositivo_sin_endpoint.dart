import '../dominio/puertos/registro_de_dispositivo.dart';

/// **Hueco declarado**: el backend todavía no publica dónde registrar el token del
/// dispositivo. Se buscó en `servicios/notificaciones/.../openapi/notificaciones.yaml`
/// (y en el resto de los OpenAPI) y no hay ninguna operación de alta de token; el
/// emisor del PR #642 recibe el token ya resuelto. Inventar la ruta acá sería un
/// contrato que nadie atiende.
///
/// Hasta que exista, esto **no sale a la red** y contesta [ResultadoDeRegistro.sinEndpoint]:
/// la app obtiene el token, el backend todavía no lo conoce, y la bandeja sigue siendo
/// la fuente de verdad (ADR-035). Cuando el endpoint exista, se reemplaza por un
/// adaptador sobre el cliente generado, sin tocar `AvisosPushFirebase`.
class RegistroDeDispositivoSinEndpoint implements RegistroDeDispositivo {
  const RegistroDeDispositivoSinEndpoint();

  @override
  Future<ResultadoDeRegistro> registrar({
    required String token,
    required String plataforma,
  }) async => ResultadoDeRegistro.sinEndpoint;
}
