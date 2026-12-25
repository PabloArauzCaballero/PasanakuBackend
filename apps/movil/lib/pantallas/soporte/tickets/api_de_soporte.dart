import 'dart:typed_data';

import 'package:dio/dio.dart';

import 'fallo_de_soporte.dart';
import 'ticket.dart';

/// El puerto de soporte: las operaciones de CU-160 que usa la app.
abstract interface class ApiDeSoporte {
  Future<AtencionDeSoporte> consultarAtencion();
  Future<Ticket> abrirTicket({
    required String idCliente,
    required CategoriaDeTicket categoria,
    required String asunto,
    required String descripcion,
    ReferenciaDeTicket? referencia,
  });
  Future<PaginaDeTickets> listarMisTickets({String? cursor});
  Future<Ticket> verMiTicket(String id);
  Future<PaginaDelHilo> listarMensajes(String id, {int? antes, int? despues});
  Future<MensajeDeTicket> escribir(
    String id, {
    required String idCliente,
    String? texto,
    String? adjuntoId,
  });
  Future<String> subirFoto(String id, List<int> bytes);
  Future<Uint8List> verFoto(String id, String adjuntoId);
  Future<void> marcarLeido(String id, int hastaSecuencia);
  Future<Ticket> cerrar(String id);
  Future<String> emitirBoleto();
}

/// Sobre el `Dio` de la app (gateway, bearer, traza y refresco ya puestos), igual que
/// el chat: la app no lleva ese cliente generado (brecha B1 de L3).
class ApiDeSoporteDio implements ApiDeSoporte {
  ApiDeSoporteDio(this._dio);
  final Dio _dio;

  static const _base = '/conversaciones/soporte';
  String _t(String id) => '$_base/tickets/${Uri.encodeComponent(id)}';

  Future<Json> _json(Future<Response<Object?>> Function() pedido) async {
    final d = (await _pedir(pedido)).data;
    if (d is Json) return d;
    throw const FormatException('Contrato roto: se esperaba un objeto');
  }

  Future<Response<Object?>> _pedir(
    Future<Response<Object?>> Function() pedido,
  ) async {
    try {
      return await pedido();
    } on DioException catch (e) {
      throw FalloDeSoporte.desde(e);
    }
  }

  @override
  Future<AtencionDeSoporte> consultarAtencion() async =>
      AtencionDeSoporte.desde(await _json(() => _dio.get('$_base/horario')));

  @override
  Future<Ticket> abrirTicket({
    required String idCliente,
    required CategoriaDeTicket categoria,
    required String asunto,
    required String descripcion,
    ReferenciaDeTicket? referencia,
  }) async => Ticket.desde(
    await _json(
      () => _dio.post(
        '$_base/tickets',
        data: {
          'idCliente': idCliente,
          'categoria': categoria.codigo,
          'asunto': asunto,
          'descripcion': descripcion,
          if (referencia != null)
            'referencia': {'tipo': referencia.tipo, 'id': referencia.id},
        },
      ),
    ),
  );

  @override
  Future<PaginaDeTickets> listarMisTickets({String? cursor}) async {
    final j = await _json(
      () => _dio.get('$_base/tickets', queryParameters: {'cursor': ?cursor}),
    );
    return (
      elementos: [
        for (final t in j['elementos']! as List) Ticket.desde(t as Json),
      ],
      proximoCursor: j['proximoCursor'] as String?,
    );
  }

  @override
  Future<Ticket> verMiTicket(String id) async =>
      Ticket.desde(await _json(() => _dio.get(_t(id))));

  @override
  Future<PaginaDelHilo> listarMensajes(
    String id, {
    int? antes,
    int? despues,
  }) async {
    final j = await _json(
      () => _dio.get(
        '${_t(id)}/mensajes',
        queryParameters: {
          'antesDeSecuencia': ?antes,
          'despuesDeSecuencia': ?despues,
        },
      ),
    );
    return (
      elementos: [
        for (final m in j['elementos']! as List)
          MensajeDeTicket.desde(m as Json),
      ],
      hayAnteriores: j['hayAnteriores'] == true,
      hayPosteriores: j['hayPosteriores'] == true,
    );
  }

  @override
  Future<MensajeDeTicket> escribir(
    String id, {
    required String idCliente,
    String? texto,
    String? adjuntoId,
  }) async => MensajeDeTicket.desde(
    await _json(
      () => _dio.post(
        '${_t(id)}/mensajes',
        data: {
          'idCliente': idCliente,
          'texto': ?texto,
          'adjuntoId': ?adjuntoId,
        },
      ),
    ),
  );

  @override
  Future<String> subirFoto(String id, List<int> bytes) async => _texto(
    await _json(
      () => _dio.post(
        '${_t(id)}/adjuntos',
        data: FormData.fromMap({
          'archivo': MultipartFile.fromBytes(bytes, filename: 'foto'),
        }),
      ),
    ),
    'adjuntoId',
  );

  @override
  Future<Uint8List> verFoto(String id, String adjuntoId) async {
    final r = await _pedir(
      () => _dio.get<List<int>>(
        '${_t(id)}/adjuntos/${Uri.encodeComponent(adjuntoId)}',
        options: Options(
          responseType: ResponseType.bytes,
          headers: {'Accept': '*/*'},
        ),
      ),
    );
    final datos = r.data;
    return datos is List<int> && datos.isNotEmpty
        ? Uint8List.fromList(datos)
        : throw const FormatException('Contrato roto: la foto vino vacía');
  }

  @override
  Future<void> marcarLeido(String id, int hastaSecuencia) => _pedir(
    () => _dio.post(
      '${_t(id)}/lectura',
      data: {'hastaSecuencia': hastaSecuencia},
    ),
  );

  @override
  Future<Ticket> cerrar(String id) async =>
      Ticket.desde(await _json(() => _dio.post('${_t(id)}/cierre')));

  @override
  Future<String> emitirBoleto() async => _texto(
    await _json(() => _dio.post('$_base/tiempo-real/boletos')),
    'boleto',
  );

  static String _texto(Json j, String clave) {
    final v = j[clave];
    if (v is String && v.isNotEmpty) return v;
    throw FormatException('Contrato roto: $clave');
  }
}
