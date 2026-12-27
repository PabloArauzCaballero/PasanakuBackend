import 'dart:typed_data';

import 'package:dio/dio.dart';

import '../dominio/api_de_conversaciones.dart';
import '../dominio/lectura_json.dart';
import 'pedido_del_chat.dart';

/// Adaptador REST del chat sobre el `Dio` de la app (gateway, bearer, traza y
/// refresco ya instalados por `instalarInterceptores`). Brecha B1 del PLAN: no es
/// el cliente generado; las rutas y cuerpos salen de `conversaciones.yaml` 0.1.0.
class ApiDeConversacionesDio implements ApiDeConversaciones {
  ApiDeConversacionesDio(this._dio);
  final Dio _dio;

  static const _base = '/conversaciones';
  String _c(String id) => '$_base/${Uri.encodeComponent(id)}';
  String _a(String c, String a) =>
      '${_c(c)}/adjuntos/${Uri.encodeComponent(a)}';
  String _m(String c, String m) =>
      '${_c(c)}/mensajes/${Uri.encodeComponent(m)}';

  @override
  Future<Conversacion> iniciarConversacion(
    String socioId, {
    String? publicacionId,
  }) async => conversacionDesde(
    await pedirJson(
      () => _dio.post(
        _base,
        data: {'socioId': socioId, 'publicacionId': ?publicacionId},
      ),
    ),
  );

  @override
  Future<PaginaDeConversaciones> listarMisConversaciones({
    String? cursor,
  }) async {
    final j = await pedirJson(
      () => _dio.get(_base, queryParameters: {'cursor': ?cursor}),
    );
    return paginaDeConversacionesDesde(j);
  }

  @override
  Future<Conversacion> verConversacion(String conversacionId) async =>
      conversacionDesde(await pedirJson(() => _dio.get(_c(conversacionId))));

  @override
  Future<PaginaDeMensajes> listarMensajes(
    String conversacionId, {
    int? antesDeSecuencia,
    int? despuesDeSecuencia,
  }) async => paginaDeMensajesDesde(
    await pedirJson(
      () => _dio.get(
        '${_c(conversacionId)}/mensajes',
        queryParameters: {
          'antesDeSecuencia': ?antesDeSecuencia,
          'despuesDeSecuencia': ?despuesDeSecuencia,
        },
      ),
    ),
  );

  @override
  Future<Mensaje> enviarMensaje(
    String conversacionId,
    EntradaMensaje entrada,
  ) async => mensajeDesde(
    await pedirJson(
      () => _dio.post('${_c(conversacionId)}/mensajes', data: entrada.aJson()),
    ),
  );

  @override
  Future<Adjunto> subirAdjunto(
    String conversacionId, {
    required List<int> bytes,
    required String nombre,
    int? duracionMs,
  }) async => adjuntoDesde(
    await pedirJson(
      () => _dio.post(
        '${_c(conversacionId)}/adjuntos',
        data: FormData.fromMap({
          'archivo': MultipartFile.fromBytes(bytes, filename: nombre),
          'duracionMs': ?duracionMs,
        }),
      ),
    ),
  );

  @override
  Future<Uri> verAdjunto(String c, String a) async {
    final url = (await pedirJson(() => _dio.get(_a(c, a))))['url'];
    if (url is! String) throw const FormatException('Contrato roto: url');
    return Uri.parse(url);
  }

  @override
  Future<Uint8List> verContenidoDeAdjunto(String c, String a) =>
      pedirBytes((o) => _dio.get('${_a(c, a)}/contenido', options: o));

  @override
  Future<Mensaje> reaccionar(String c, String m, Reaccion r) async =>
      mensajeDesde(
        await pedirJson(
          () => _dio.put('${_m(c, m)}/reaccion', data: {'reaccion': r.codigo}),
        ),
      );

  @override
  Future<void> quitarReaccion(String c, String m) =>
      pedir(() => _dio.delete('${_m(c, m)}/reaccion'));

  @override
  Future<void> borrarMensaje(String c, String m, AlcanceDeBorrado a) => pedir(
    () => _dio.post('${_m(c, m)}/borrado', data: {'alcance': a.codigo}),
  );

  @override
  Future<void> denunciarMensaje(
    String c,
    String m,
    MotivoDenuncia motivo, {
    String? detalle,
  }) => pedir(
    () => _dio.post(
      '${_m(c, m)}/denuncia',
      data: {'motivo': motivo.codigo, 'detalle': ?detalle},
    ),
  );

  @override
  Future<void> marcarLectura(String c, int hastaSecuencia) => pedir(
    () =>
        _dio.post('${_c(c)}/lectura', data: {'hastaSecuencia': hastaSecuencia}),
  );

  @override
  Future<({List<EventoDeConversacion> eventos, int ultimaVersion})>
  listarEventos(String c, int desdeVersion) async => paginaDeEventosDesde(
    await pedirJson(
      () => _dio.get(
        '${_c(c)}/eventos',
        queryParameters: {'desdeVersion': desdeVersion},
      ),
    ),
  );

  @override
  Future<Conversacion> bloquear(String c) async =>
      conversacionDesde(await pedirJson(() => _dio.put('${_c(c)}/bloqueo')));

  @override
  Future<Conversacion> desbloquear(String c) async =>
      conversacionDesde(await pedirJson(() => _dio.delete('${_c(c)}/bloqueo')));

  @override
  Future<PreferenciasDeConversacion> cambiarPreferencias(
    String c, {
    Silencio? silencio,
    bool? vistoDesactivado,
  }) async => preferenciasDesde(
    await pedirJson(
      () => _dio.put(
        '${_c(c)}/preferencias',
        data: {
          'silencio': ?silencio?.codigo,
          'vistoDesactivado': ?vistoDesactivado,
        },
      ),
    ),
  );

  @override
  Future<bool> verVistoGlobalDesactivado() async =>
      leerVistoGlobal(await pedirJson(() => _dio.get('$_base/preferencias')));

  @override
  Future<bool> cambiarVistoGlobal({required bool desactivado}) async =>
      leerVistoGlobal(
        await pedirJson(
          () => _dio.put(
            '$_base/preferencias',
            data: {'vistoDesactivadoGlobal': desactivado},
          ),
        ),
      );

  @override
  Future<String> emitirBoleto() async {
    final j = await pedirJson(() => _dio.post('$_base/tiempo-real/boletos'));
    final b = j['boleto'];
    if (b is String && b.length >= 43) return b;
    throw const FormatException('Contrato roto: boleto');
  }
}
