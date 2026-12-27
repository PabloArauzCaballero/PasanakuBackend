import 'package:dio/dio.dart';

import '../../comun.dart';

/// `GET /reclamos/propios` simulado (regla 65): contesta, en orden, lo que la prueba pone
/// en [paginas]. Va antes de los interceptores reales, que traducen los rechazos.
class ServidorDeReclamos extends Interceptor {
  final paginas = <(int, Object?)>[];
  final pedidos = <RequestOptions>[];

  Dio dio() => dioSimulado().dio..interceptors.insert(0, this);

  @override
  void onRequest(RequestOptions o, RequestInterceptorHandler h) {
    if (!o.path.endsWith('/reclamos/propios') || o.method != 'GET') {
      return h.next(o);
    }
    pedidos.add(o);
    final (estado, cuerpo) = paginas.removeAt(0);
    if (estado == 0) {
      return h.reject(
        DioException.connectionError(requestOptions: o, reason: 'sin red'),
        true,
      );
    }
    final r = Response<Object?>(
      requestOptions: o,
      statusCode: estado,
      data: cuerpo,
    );
    if (estado < 400) return h.resolve(r);
    h.reject(
      DioException.badResponse(
        statusCode: estado,
        requestOptions: o,
        response: r,
      ),
      true,
    );
  }
}

Map<String, Object?> pagina(
  List<Map<String, Object?>> items, {
  String? fecha,
  String? id,
}) => {'items': items, 'proximaFecha': fecha, 'proximoId': id};

/// Datos sintéticos con la forma de `MiReclamo`.
Map<String, Object?> reclamoDePrueba(
  int n, {
  String categoria = 'COMISION',
  String producto = 'Mi billetera',
  String estado = 'INGRESADO',
  bool prorrogado = false,
  bool vencido = false,
  String? monto,
  String? resultado,
  String? respuesta,
}) => {
  'reclamoId': '00000000-0000-4000-8000-00000000000$n',
  'codigo': 'REC-2026-00000$n',
  'categoria': categoria,
  'producto': producto,
  'descripcion': 'Me descontaron dos veces la misma comisión',
  'montoReclamado': monto,
  'moneda': monto == null ? null : 'BOB',
  'estado': estado,
  // 03:00 UTC es el día anterior en La Paz.
  'fechaIngreso': '2026-12-22T03:00:00Z',
  'limiteVigente': '2026-12-29T03:00:00Z',
  'prorrogado': prorrogado,
  'vencido': vencido,
  'resultado': resultado,
  'respuesta': respuesta,
  'fechaRespuesta': respuesta == null ? null : '2026-12-24T14:00:00Z',
};

/// Uno por cada cosa que la persona puede encontrarse.
List<Map<String, Object?>> reclamosVariados() => [
  reclamoDePrueba(1, monto: '1240.50'),
  reclamoDePrueba(
    2,
    categoria: 'GRUPO',
    producto: 'Un pago con QR',
    estado: 'EN_ANALISIS',
    prorrogado: true,
  ),
  reclamoDePrueba(3, categoria: 'SALDO', vencido: true),
  reclamoDePrueba(
    4,
    estado: 'RESPONDIDO',
    resultado: 'PARCIAL',
    respuesta:
        'Te devolvimos una de las dos comisiones. La otra corresponde a otro retiro.',
  ),
];
