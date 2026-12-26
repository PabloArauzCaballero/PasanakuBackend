import 'dart:convert';

import 'package:aportaya_movil/pantallas/notificaciones/dominio.dart';
import 'package:aportaya_movil/pantallas/notificaciones/dominio/mis_avisos.dart';
import 'package:aportaya_movil/pantallas/notificaciones/proveedor_bandeja.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/misc.dart' show Override;

class _BandejaFija extends BandejaNotificaciones {
  _BandejaFija(super.grupo, this.avisos);
  final List<Notificacion> avisos;

  @override
  Future<PaginaDeAvisos> build() async => (
    avisos: grupo == GrupoDeAvisos.cuenta ? avisos : const <Notificacion>[],
    sinLeerDeCuenta: avisos.where((a) => !a.leida).length,
    sinLeerDePublicidad: 0,
    siguiente: null,
  );
}

/// La bandeja con estos avisos, sin red.
Override bandejaCon(List<Notificacion> avisos) =>
    bandejaProvider.overrideWith2((grupo) => _BandejaFija(grupo, avisos));

String idDeAviso(int i) =>
    'e8400000-0000-4000-8000-${i.toString().padLeft(12, '0')}';

/// DOBLE declarado del servidor de avisos (regla 65), con la semántica del contrato de
/// `/bandeja`: ordena, pagina, cuenta y marca. No prueba el servidor.
class ServidorDeAvisos implements HttpClientAdapter {
  final avisos = <Map<String, Object?>>[];
  final pedidos = <RequestOptions>[];
  int tamano = 25;

  /// Si no es nulo, contesta esto a la operación cuyo camino termina así.
  final fallas = <String, int>{};

  void llega(
    int i,
    DateTime cuando, {
    String grupo = 'CUENTA',
    String? ruta,
    String? titulo,
    bool leido = false,
  }) => avisos.add({
    'avisoId': idDeAviso(i),
    'grupo': grupo,
    'titulo': titulo ?? 'Aviso $i',
    'detalle': 'Detalle sintético $i.',
    'recibidoEn': cuando.toUtc().toIso8601String(),
    'leido': leido,
    'ruta': ?ruta,
  });

  Iterable<RequestOptions> con(String metodo) =>
      pedidos.where((p) => p.method == metodo);

  @override
  Future<ResponseBody> fetch(RequestOptions o, _, _) async {
    pedidos.add(o);
    for (final MapEntry(key: fin, value: estado) in fallas.entries) {
      if (o.path.endsWith(fin)) {
        return _json({
          'codigo': 'AP-GW-503',
          'mensaje': 'x',
          'trazaId': 't-sintetica',
        }, estado);
      }
    }
    if (o.method == 'GET' && o.path == '/bandeja') return _pagina(o);
    if (o.path == '/bandeja/leidos') {
      final datos = o.data;
      final cuerpo = (datos is String ? jsonDecode(datos) : datos) as Map;
      final hasta = DateTime.parse(cuerpo['hasta'] as String);
      for (final a in avisos) {
        if (a['grupo'] == cuerpo['grupo'] &&
            !DateTime.parse(a['recibidoEn']! as String).isAfter(hasta)) {
          a['leido'] = true;
        }
      }
      return ResponseBody.fromString('', 204);
    }
    if (o.path.endsWith('/leido')) {
      final id = o.path.split('/')[2];
      avisos.firstWhere((a) => a['avisoId'] == id)['leido'] = true;
      return ResponseBody.fromString('', 204);
    }
    return _json({'codigo': 'X', 'mensaje': 'x', 'trazaId': 't'}, 404);
  }

  ResponseBody _pagina(RequestOptions o) {
    final desde = o.queryParameters['antesDeId']?.toString();
    final grupo = o.queryParameters['grupo'].toString();
    // Igual que el servidor de verdad: la fecha va en ISO-8601, no como la escribe Dart.
    final antesDe = o.queryParameters['antesDe'];
    if (antesDe != null && !RegExp(r'^\d{4}-\d\d-\d\dT').hasMatch('$antesDe')) {
      return _json({
        'codigo': 'AP-VAL-02',
        'mensaje': 'x',
        'trazaId': 't-sintetica',
      }, 400);
    }
    final suyos =
        [
          for (final a in avisos)
            if (grupo.endsWith(a['grupo']! as String)) a,
        ]..sort(
          (a, b) => (b['recibidoEn']! as String).compareTo(
            a['recibidoEn']! as String,
          ),
        );
    final inicio = desde == null
        ? 0
        : suyos.indexWhere((a) => a['avisoId'] == desde) + 1;
    final pagina = suyos.skip(inicio).take(tamano).toList();
    final hayMas = inicio + pagina.length < suyos.length;
    int sinLeer(String g) =>
        avisos.where((a) => a['grupo'] == g && a['leido'] == false).length;
    return _json({
      'items': pagina,
      'sinLeerDeCuenta': sinLeer('CUENTA'),
      'sinLeerDePublicidad': sinLeer('PUBLICIDAD'),
      if (hayMas) 'proximoAntesDe': pagina.last['recibidoEn'],
      if (hayMas) 'proximoAntesDeId': pagina.last['avisoId'],
    }, 200);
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
