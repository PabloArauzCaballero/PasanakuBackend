import 'dart:convert';
import 'dart:typed_data';

import 'package:aportaya_movil/dominio/errores.dart';
import 'package:dio/dio.dart';

/// Un DOBLE de `auditoria` 1.1.0 para «Mis datos»: responde datos SINTÉTICOS y recuerda lo que se le
/// pidió. No es el servicio.
class ServidorDeMisDatos implements HttpClientAdapter {
  ServidorDeMisDatos(this.pedidos);

  final List<Map<String, dynamic>> pedidos;

  /// Cuerpo y clave de idempotencia de cada pedido que llegó.
  final enviados = <(Map<String, dynamic>, String)>[];
  bool caido = false;
  int respuestaAlPedir = 201;

  Dio get dio => Dio(BaseOptions(baseUrl: 'http://doble.invalid'))
    ..httpClientAdapter = this
    ..interceptors.add(
      InterceptorsWrapper(
        onError: (e, h) => h.next(
          e.copyWith(
            error: ErrorDeApi(
              codigo: '${(e.response?.data as Map?)?['codigo']}',
              trazaId: 'traza-doble',
              estado: e.response?.statusCode ?? 0,
            ),
          ),
        ),
      ),
    );

  @override
  Future<ResponseBody> fetch(
    RequestOptions o,
    Stream<Uint8List>? cuerpo,
    Future<void>? cancelar,
  ) async {
    if (o.method == 'POST') {
      final datos = o.data as Map<String, dynamic>;
      enviados.add((datos, '${o.headers['Idempotency-Key']}'));
      if (respuestaAlPedir != 201) {
        return _json(respuestaAlPedir, {
          'codigo': respuestaAlPedir == 422 ? 'AP-CU07-04' : 'AP-INT-01',
        });
      }
      final nuevo = pedidoDeDatos(
        id: 'nuevo-${enviados.length}',
        tipo: '${datos['tipo']}',
        descripcion: '${datos['descripcion']}',
      );
      pedidos.insert(0, nuevo);
      return _json(201, nuevo);
    }
    if (caido) return _json(500, {'codigo': 'AP-INT-01'});
    return _json(200, {
      'diasHabilesDePlazo': 15,
      'pedidos': pedidos,
      'seConserva': [
        {
          'que': 'Tus movimientos y pagos',
          'anios': 15,
          'bases': ['Código de Comercio art. 52'],
        },
        {
          'que': 'Otros registros que nos exigen las normas',
          'anios': 20,
          'bases': <String>[],
        },
      ],
    });
  }

  static ResponseBody _json(int estado, Object cuerpo) =>
      ResponseBody.fromString(
        jsonEncode(cuerpo),
        estado,
        headers: {
          Headers.contentTypeHeader: [Headers.jsonContentType],
        },
      );

  @override
  void close({bool force = false}) {}
}

Map<String, dynamic> pedidoDeDatos({
  required String id,
  required String tipo,
  required String descripcion,
  String estado = 'RECIBIDA',
  bool borradoAprobado = false,
  String? respuesta,
}) => {
  'solicitudId': id,
  'tipo': tipo,
  'descripcion': descripcion,
  'estado': estado,
  'recibidaEn': '2026-12-24T12:00:00Z',
  'respondemosHasta': '2027-01-16T03:59:59Z',
  'borradoAprobado': borradoAprobado,
  'respuesta': respuesta,
  'atendidaEn': respuesta == null ? null : '2026-12-25T12:00:00Z',
};

ServidorDeMisDatos servidorDeMisDatos({List<Map<String, dynamic>>? pedidos}) =>
    ServidorDeMisDatos([
      ...pedidos ??
          [
            pedidoDeDatos(
              id: 'p-1',
              tipo: 'CANCELACION',
              descripcion: 'Ya no uso la aplicación, borren mis datos.',
              estado: 'EN_PROCESO',
              borradoAprobado: true,
            ),
            pedidoDeDatos(
              id: 'p-2',
              tipo: 'RECTIFICACION',
              descripcion: 'A mi apellido le falta una letra.',
              estado: 'ATENDIDA',
              respuesta: 'Corregimos tu apellido como lo pediste.',
            ),
          ],
    ]);
