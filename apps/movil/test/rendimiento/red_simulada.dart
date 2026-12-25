import 'dart:convert';
import 'dart:typed_data';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';

import '../comun.dart';

/// Una llamada que llegó a la red simulada.
typedef Llamada = ({String metodo, String ruta, int inicio});

/// Red SINTÉTICA para medir latencia (DOBLE declarado, regla 65): cada pedido tarda lo mismo
/// ([demora]) y queda anotado. Corre sobre el reloj falso de `testWidgets`, así que el tiempo
/// medido es el de la red simulada y no el de la máquina: es repetible. No mide un teléfono.
class RedSimulada implements HttpClientAdapter {
  RedSimulada(
    this.respuestas, {
    this.demora = const Duration(milliseconds: 150),
  });

  /// Patrón de ruta → (estado, cuerpo). Lo que no está responde 404.
  final Map<RegExp, (int, Object?) Function(RequestOptions)> respuestas;
  final Duration demora;
  final llamadas = <Llamada>[];

  /// Milisegundos virtuales; los avanza quien bombea los cuadros.
  int ahora = 0;
  int _enVuelo = 0;
  int maximoEnVuelo = 0;

  int veces(String patron) =>
      llamadas.where((l) => RegExp(patron).hasMatch(l.ruta)).length;

  Dio dio(Sesion sesion) {
    final d = Dio(
      BaseOptions(
        baseUrl: 'https://pruebas.aportaya.bo/api/v1',
        headers: {'Accept': 'application/json'},
      ),
    )..httpClientAdapter = this;
    instalarInterceptores(d, sesion);
    return d;
  }

  @override
  Future<ResponseBody> fetch(
    RequestOptions o,
    Stream<Uint8List>? cuerpo,
    Future<void>? cancelado,
  ) async {
    llamadas.add((metodo: o.method, ruta: o.path, inicio: ahora));
    _enVuelo++;
    if (_enVuelo > maximoEnVuelo) maximoEnVuelo = _enVuelo;
    await Future<void>.delayed(demora);
    _enVuelo--;
    final clave = respuestas.keys.where((r) => r.hasMatch(o.path)).firstOrNull;
    final (estado, json) = clave == null
        ? (404, {'codigo': 'AP-VAL-05', 'mensaje': 'sin ruta', 'trazaId': 't'})
        : respuestas[clave]!(o);
    return ResponseBody.fromString(
      jsonEncode(json),
      estado,
      headers: {
        Headers.contentTypeHeader: [Headers.jsonContentType],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

/// Un JWT sintético: la app lee `sub` y `permisos` sin validar la firma (identidad
/// verificada).
String jwtSintetico(String usuarioId, {bool verificada = true}) {
  String parte(Object o) =>
      base64Url.encode(utf8.encode(jsonEncode(o))).replaceAll('=', '');
  final carga = {
    'sub': usuarioId,
    'permisos': [if (verificada) 'BILLETERA_VER'],
  };
  return '${parte({'alg': 'none'})}.${parte(carga)}.firma';
}

Future<Sesion> sesionConUsuario(
  String usuarioId, {
  bool verificada = true,
}) async {
  final sesion = Sesion(
    AlmacenEnMemoria(),
    () => DateTime.utc(2026, 12, 25, 12),
  );
  await sesion.abrir(
    acceso: jwtSintetico(usuarioId, verificada: verificada),
    refresco: 'refresco-sintetico',
  );
  return sesion;
}
