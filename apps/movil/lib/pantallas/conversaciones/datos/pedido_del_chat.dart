import 'dart:typed_data';

import 'package:dio/dio.dart';

import '../dominio/api_de_conversaciones.dart';
import '../dominio/lectura_json.dart';

/// Ejecuta un pedido y convierte cualquier `DioException` en `FalloDelChat`: con
/// los interceptores de la app (`ErrorDeApi`/`ErrorDeRed`) o sin ellos, lo que se
/// mira es el estado, el `codigo` del cuerpo y `Retry-After`.
Future<Response<Object?>> pedir(
  Future<Response<Object?>> Function() pedido,
) async {
  try {
    return await pedido();
  } on DioException catch (e) {
    throw traducirFallo(e);
  }
}

/// Como [pedir], pero exige un objeto JSON en el cuerpo.
Future<Json> pedirJson(Future<Response<Object?>> Function() pedido) async {
  final d = (await pedir(pedido)).data;
  if (d is Map<String, Object?>) return d;
  throw const FormatException('Contrato roto: se esperaba un objeto');
}

/// Bytes, o JSON si es un rechazo: el Dio de la app pide solo JSON por omisión.
Future<Uint8List> pedirBytes(
  Future<Response<Object?>> Function(Options) pedido,
) async {
  final opciones = Options(
    responseType: ResponseType.bytes,
    headers: {'Accept': '*/*'},
  );
  final d = (await pedir(() => pedido(opciones))).data;
  if (d is List<int> && d.isNotEmpty) return Uint8List.fromList(d);
  throw const FormatException('Contrato roto: el archivo vino vacío');
}

FalloDelChat traducirFallo(DioException e) {
  final r = e.response;
  if (r == null) return FalloDelChat.desde();
  final d = r.data;
  final codigo = d is Map && d['codigo'] is String
      ? d['codigo'] as String
      : null;
  final traza = d is Map && d['trazaId'] is String
      ? d['trazaId'] as String
      : null;
  final segundos = int.tryParse(r.headers.value('retry-after') ?? '');
  return FalloDelChat.desde(
    estado: r.statusCode,
    codigo: codigo,
    trazaId: traza,
    reintentarEn: segundos == null || segundos < 1
        ? null
        : Duration(seconds: segundos),
  );
}

PaginaDeConversaciones paginaDeConversacionesDesde(Json j) {
  final elementos = j['elementos'];
  if (elementos is! List) throw const FormatException('Contrato roto');
  return PaginaDeConversaciones([
    for (final c in elementos.cast<Json>()) conversacionDesde(c),
  ], proximoCursor: j['proximoCursor'] as String?);
}

bool leerVistoGlobal(Json j) {
  final v = j['vistoDesactivadoGlobal'];
  if (v is bool) return v;
  throw const FormatException('Contrato roto: vistoDesactivadoGlobal');
}
