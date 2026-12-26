import 'dart:convert';
import 'dart:typed_data';
import 'dart:ui';

import 'package:dio/dio.dart';

const vistaSintetica = '7c13bd75-79f6-4b5f-85e5-d62af60a28d4';
const socioSintetico = '3ac75360-31c0-43be-8b07-10de6c87971e';

Map<String, Object> anuncioSintetico({bool conTienda = true}) => {
  'impresionId': vistaSintetica,
  'anunciante': 'Panadería Sintética',
  'titulo': 'Dos por uno en marraquetas',
  'texto': 'Solo los sábados, en la tienda de la esquina.',
  if (conTienda) 'socioId': socioSintetico,
};

/// Doble declarado del gateway (regla 65): responde el anuncio, su imagen y el toque, y anota
/// todo lo que le piden. No prueba el servidor.
class GatewayDeAnuncios implements HttpClientAdapter {
  GatewayDeAnuncios({this.anuncio, this.imagen, this.estado = 200});

  Map<String, Object>? anuncio;
  Uint8List? imagen;
  int estado;
  int estadoDelToque = 204;
  Duration demora = Duration.zero;
  final pedidos = <RequestOptions>[];

  Iterable<RequestOptions> get vistas =>
      pedidos.where((p) => p.method == 'POST' && p.path.endsWith('/vistas'));
  Iterable<RequestOptions> get toques =>
      pedidos.where((p) => p.method == 'POST' && p.path.contains('toque'));

  @override
  Future<ResponseBody> fetch(RequestOptions o, _, _) async {
    pedidos.add(o);
    if (demora > Duration.zero) await Future<void>.delayed(demora);
    if (o.path.endsWith('/vistas')) {
      final a = anuncio;
      if (estado == 200 && a != null) return _json(a, 200);
      return _json({
        'codigo': 'AP-CU113-01',
        'mensaje': 'Sin anuncio elegible',
        'trazaId': 't-sintetica',
      }, estado == 200 ? 404 : estado);
    }
    if (o.path.endsWith('/imagen')) {
      final i = imagen;
      return i == null
          ? ResponseBody.fromString('', 404)
          : ResponseBody.fromBytes(
              i,
              200,
              headers: {
                Headers.contentTypeHeader: ['image/png'],
              },
            );
    }
    if (o.path.contains('toque')) {
      return ResponseBody.fromString('', estadoDelToque);
    }
    if (o.path == '/grupos/participaciones') {
      return _json([
        {
          'grupoId': socioSintetico,
          'participanteId': vistaSintetica,
          'estado': 'ACTIVO',
          'nombreDelGrupo': 'Ahorro sintético',
          'montoAporte': '500.00',
          'moneda': 'BOB',
          'esOrganizador': false,
        },
      ], 200);
    }
    // «Lo que te toca»: sin repartos ni retiros.
    if (o.path == '/billetera/repartos' || o.path == '/grupos/mis-retiros') {
      return _json({'items': <Object>[]}, 200);
    }
    return _json({'codigo': 'X', 'mensaje': 'x', 'trazaId': 't'}, 404);
  }

  static ResponseBody _json(Object cuerpo, int estado) =>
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

/// La foto de un anuncio, dibujada acá: nada de nadie.
Future<Uint8List> fotoSintetica() async {
  final grabador = PictureRecorder();
  const lienzo = Rect.fromLTWH(0, 0, 800, 400);
  final canvas = Canvas(grabador)
    ..drawRect(lienzo, Paint()..color = const Color(0xFFE8B45A));
  for (var i = 0; i < 4; i++) {
    canvas.drawOval(
      Rect.fromLTWH(60.0 + i * 180, 130, 150, 140),
      Paint()..color = const Color(0xFF9A5B1E),
    );
  }
  final imagen = await grabador.endRecording().toImage(800, 400);
  final datos = await imagen.toByteData(format: ImageByteFormat.png);
  return datos!.buffer.asUint8List();
}
