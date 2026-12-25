import 'package:aportaya_cliente_notificaciones/aportaya_cliente_notificaciones.dart'
    as notificaciones;
import 'package:dio/dio.dart';

import '../dominio/puertos/registro_de_dispositivo.dart';

/// Registra el token de avisos de este dispositivo en `notificaciones`
/// (`PUT /notificaciones/canal-push`) con el cliente generado del contrato.
///
/// La persona es la de la sesión (el interceptor del `Dio` pone el `Authorization`):
/// el cuerpo no lleva usuario. **El token nunca se loguea** (regla 90.2.1): ni se
/// escribe a una bitácora ni se copia a un mensaje de error.
///
/// Degradación: nada de lo que pase acá rompe la app. Sin red, plazo vencido, 5xx o
/// 429 → [ResultadoDeRegistro.fallaTransitoria] (se reintenta en la próxima sesión o
/// al rotarse el token); el resto de los 4xx → [ResultadoDeRegistro.rechazado]. En
/// ambos casos la bandeja sigue siendo la fuente de verdad (ADR-035).
class RegistroDeDispositivoNotificaciones implements RegistroDeDispositivo {
  /// [dio] se pide perezoso: el `Dio` de la app no existe con la configuración de
  /// gateway inválida y esto no debe romper el arranque.
  RegistroDeDispositivoNotificaciones(this._dio);

  final Dio Function() _dio;

  @override
  Future<ResultadoDeRegistro> registrar({
    required String token,
    required String plataforma,
  }) async {
    final p = _plataforma(plataforma);
    if (p == null) return ResultadoDeRegistro.rechazado;
    try {
      await notificaciones.DefaultApi(_dio()).registrarCanalPush(
        entradaCanalPush: notificaciones.EntradaCanalPush(
          token: token,
          plataforma: p,
        ),
      );
      return ResultadoDeRegistro.registrado;
    } on DioException catch (e) {
      final estado = e.response?.statusCode;
      final definitivo =
          estado != null &&
          estado >= 400 &&
          estado < 500 &&
          estado != 408 &&
          estado != 429;
      return definitivo
          ? ResultadoDeRegistro.rechazado
          : ResultadoDeRegistro.fallaTransitoria;
    } catch (_) {
      return ResultadoDeRegistro.fallaTransitoria;
    }
  }

  /// Baja del canal al cerrar sesión (`DELETE /notificaciones/canal-push`). Mejor
  /// esfuerzo: devuelve `false` ante cualquier falla y nunca lanza.
  Future<bool> darDeBaja({Map<String, dynamic>? headers}) async {
    try {
      await notificaciones.DefaultApi(
        _dio(),
      ).darDeBajaCanalPush(headers: headers);
      return true;
    } catch (_) {
      return false;
    }
  }

  notificaciones.EntradaCanalPushPlataformaEnum? _plataforma(String valor) {
    switch (valor.toLowerCase()) {
      case 'android':
        return notificaciones.EntradaCanalPushPlataformaEnum.ANDROID;
      case 'ios':
        return notificaciones.EntradaCanalPushPlataformaEnum.IOS;
    }
    return null;
  }
}
