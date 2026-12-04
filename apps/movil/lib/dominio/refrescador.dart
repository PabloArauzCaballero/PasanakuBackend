import 'package:dio/dio.dart';

import '../proveedores/sesion.dart';

/// Un solo refresco en vuelo por vez: N peticiones que reciben `401` a la vez
/// comparten el mismo `Future` en vez de disparar un `POST /sesion/refrescar` cada
/// una. Sale por un `Dio` propio, sin los interceptores de la app: si pasara por
/// `_TrazaYSesion`, un `401` del propio refresco reentraría a este mismo mecanismo.
///
/// El refresco en vuelo se comparte **por sesión**, no por instancia (DEFECTO-003):
/// `cliente.dart`, `renovar_acceso.dart` y `habilitacion_basica.dart` crean cada uno su
/// `Refrescador`, y dos refrescos simultáneos gastarían el mismo token de refresco dos
/// veces, lo que el servidor castiga revocando la sesión por reuso.
class Refrescador {
  Refrescador(this._sesion, this._dioSinInterceptores);
  final Sesion _sesion;
  final Dio _dioSinInterceptores;
  static final Expando<Future<ResultadoDeRefresco>> _enVueloPorSesion =
      Expando();

  Future<bool> refrescar() async =>
      await intentar() == ResultadoDeRefresco.renovado;

  /// Como [refrescar], pero distingue «el servidor lo rechazó» de «no hubo
  /// respuesta» (R-B-01): solo lo primero prueba que la sesión ya no sirve.
  Future<ResultadoDeRefresco> intentar() {
    final enVuelo = _enVueloPorSesion[_sesion];
    if (enVuelo != null) return enVuelo;
    final nuevo = _hacerRefresco().whenComplete(() {
      _enVueloPorSesion[_sesion] = null;
    });
    _enVueloPorSesion[_sesion] = nuevo;
    return nuevo;
  }

  Future<ResultadoDeRefresco> _hacerRefresco() async {
    final refresco = await _sesion.tokenDeRefresco();
    if (refresco == null) return ResultadoDeRefresco.rechazado;
    try {
      final r = await _dioSinInterceptores.post<Map<String, dynamic>>(
        '/sesion/refrescar',
        data: {'refresco': refresco},
      );
      final acceso = r.data?['acceso'] as String?;
      final nuevo = r.data?['refresco'] as String?;
      if (acceso == null || nuevo == null) return ResultadoDeRefresco.rechazado;
      await _sesion.renovar(acceso: acceso, refresco: nuevo);
      return ResultadoDeRefresco.renovado;
    } on DioException catch (e) {
      return esRechazoDelRefresco(e.response)
          ? ResultadoDeRefresco.rechazado
          : ResultadoDeRefresco.sinRespuesta;
    }
  }
}

/// Solo un rechazo EXPLÍCITO del refresco prueba que la sesión ya no sirve: 401,
/// 403 o el código `AP-CU04-08` del contrato. Sin respuesta (red cortada, app
/// suspendida, plazo agotado), un 429 o un 5xx del gateway son transitorios: no se
/// sabe si el servidor lo consumió y no autorizan a cerrar la sesión (R-B-01, R-B-11).
bool esRechazoDelRefresco(Response<Object?>? respuesta) {
  if (respuesta == null) return false;
  final estado = respuesta.statusCode ?? 0;
  if (estado == 401 || estado == 403) return true;
  final cuerpo = respuesta.data;
  return cuerpo is Map && cuerpo['codigo'] == 'AP-CU04-08';
}

/// `sinRespuesta` cubre todo lo transitorio: sin respuesta, 429 y 5xx.
enum ResultadoDeRefresco { renovado, rechazado, sinRespuesta }
