import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:aportaya_movil/pantallas/conversaciones/datos/api_de_conversaciones_dio.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../../comun.dart';

/// R0 #9 — el adaptador REST está escrito a mano (B1 del PLAN): esta prueba lo ata
/// al contrato. Lee **todos** los ejemplos del simulado (`conversaciones.yaml`
/// 0.1.0, cada operación × cada escenario) y, para cada operación que la app usa,
/// verifica que pide el método y la ruta del contrato, que parsea cada respuesta 2xx
/// y que traduce cada error a un [FalloDelChat] con su estado. Doble declarado
/// (regla 65): no es el servicio real.
const _c = '31cd63ac-b4f2-42e4-853f-a148e6c02690';
const _m = 'd80f49db-3118-40ff-8917-29240927aada';
const _a = '8a4f4f64-0c2b-4a3c-9f5e-0e7a4d0b2f11';

/// Operación del contrato → cómo la llama el adaptador.
final Map<String, Future<Object?> Function(ApiDeConversaciones)> _usadas = {
  'iniciarConversacion': (a) => a.iniciarConversacion('s-1'),
  'listarMisConversaciones': (a) => a.listarMisConversaciones(),
  'verConversacion': (a) => a.verConversacion(_c),
  'listarMensajes': (a) => a.listarMensajes(_c),
  'enviarMensaje': (a) => a.enviarMensaje(
    _c,
    const EntradaMensaje(
      idCliente: 'x',
      tipo: TipoMensaje.texto,
      texto: 'hola',
    ),
  ),
  'subirAdjunto': (a) => a.subirAdjunto(_c, bytes: [1, 2, 3], nombre: 'f.jpg'),
  'verAdjunto': (a) => a.verAdjunto(_c, _a),
  'verContenidoDeAdjunto': (a) => a.verContenidoDeAdjunto(_c, _a),
  'reaccionarAMensaje': (a) => a.reaccionar(_c, _m, Reaccion.values.first),
  'quitarReaccion': (a) => a.quitarReaccion(_c, _m),
  'borrarMensaje': (a) => a.borrarMensaje(_c, _m, AlcanceDeBorrado.paraTodos),
  'denunciarMensaje': (a) =>
      a.denunciarMensaje(_c, _m, MotivoDenuncia.values.first),
  'marcarLectura': (a) => a.marcarLectura(_c, 3),
  'listarEventosDeConversacion': (a) => a.listarEventos(_c, 0),
  'bloquearConversacion': (a) => a.bloquear(_c),
  'desbloquearConversacion': (a) => a.desbloquear(_c),
  'cambiarPreferenciasDeConversacion': (a) =>
      a.cambiarPreferencias(_c, vistoDesactivado: true),
  'verPreferenciasDeChat': (a) => a.verVistoGlobalDesactivado(),
  'cambiarPreferenciasDeChat': (a) => a.cambiarVistoGlobal(desactivado: true),
  'emitirBoletoDeTiempoReal': (a) => a.emitirBoleto(),
};

/// Operaciones del contrato que el portal del socio usa y esta app no (otro lote).
const _deOtroLote = {
  'borrarCarpeta',
  'crearCarpeta',
  'editarCarpeta',
  'listarBandejaDelSocio',
  'listarCarpetasDelSocio',
  'listarDenunciasDeMensajes',
  'moverConversacionACarpeta',
  'resolverDenunciaDeMensaje',
};

/// Operación de plataforma (CU-191): la mira Sistemas en el backoffice; la app no.
const _deSistemas = {'listarEnviosFallidos'};

/// Lecturas entre servicios: las abre solo una identidad de servicio, ninguna app.
const _entreServicios = {'consultarTitularDelTicket'};

final _dir = Directory('../../packages/simulado/ejemplos/conversaciones');

/// Soporte (CU-160/161) tiene su propio adaptador y su propio inventario en
/// `test/widget/soporte/api_de_soporte_test.dart`.
bool _esDeSoporte(File f) =>
    f.readAsStringSync().contains('"ruta": "/conversaciones/soporte/');

Map<String, Map<String, Object?>> _ejemplos() => {
  for (final f in _dir.listSync().whereType<File>().where(
    (f) => f.path.endsWith('.json') && !_esDeSoporte(f),
  ))
    (jsonDecode(f.readAsStringSync()) as Map<String, Object?>)['operacion']!
            as String:
        jsonDecode(f.readAsStringSync()) as Map<String, Object?>,
};

String _ruta(String plantilla) => plantilla
    .replaceAll('{conversacionId}', _c)
    .replaceAll('{mensajeId}', _m)
    .replaceAll('{adjuntoId}', _a);

void _responder(
  DioAdapter ad,
  String operacion,
  String metodo,
  String ruta,
  int estado,
  Object? cuerpo,
) {
  // El único GET del contrato que lleva query obligatoria.
  final query = operacion == 'listarEventosDeConversacion'
      ? {'desdeVersion': 0}
      : null;
  switch (metodo) {
    case 'get':
      ad.onGet(ruta, (s) => s.reply(estado, cuerpo), queryParameters: query);
    case 'post':
      ad.onPost(ruta, (s) => s.reply(estado, cuerpo), data: Matchers.any);
    case 'put':
      ad.onPut(ruta, (s) => s.reply(estado, cuerpo), data: Matchers.any);
    case 'delete':
      ad.onDelete(ruta, (s) => s.reply(estado, cuerpo), data: Matchers.any);
    default:
      fail('método no previsto: $metodo');
  }
}

void main() {
  final todos = _ejemplos();

  test(
    'el contrato y la app se reparten las 30 operaciones, sin huérfanas',
    () {
      expect(todos.keys.toSet(), {
        ..._usadas.keys,
        ..._deOtroLote,
        ..._entreServicios,
        ..._deSistemas,
      });
    },
  );

  for (final MapEntry(key: operacion, value: ejemplo) in todos.entries) {
    final llamar = _usadas[operacion];
    if (llamar == null) continue;
    final escenarios = ejemplo['escenarios']! as Map<String, Object?>;
    for (final MapEntry(key: nombre, value: crudo) in escenarios.entries) {
      final e = crudo! as Map<String, Object?>;
      final estado = e['estado']! as int;
      final cuerpo = e['cuerpo'];
      test('$operacion · $nombre ($estado)', () async {
        final (:dio, :adaptador) = dioSimulado();
        _responder(
          adaptador,
          operacion,
          ejemplo['metodo']! as String,
          _ruta(ejemplo['ruta']! as String),
          estado,
          // El JSON del ejemplo no puede llevar un binario: acá van unos bytes.
          operacion == 'verContenidoDeAdjunto' && estado == 200
              ? Uint8List.fromList([255, 216, 255])
              : cuerpo,
        );
        final api = ApiDeConversacionesDio(dio);
        if (estado >= 200 && estado < 300) {
          await llamar(api); // el contrato se lee sin romperse
        } else {
          final f = await llamar(
            api,
          ).then<Object?>((_) => null, onError: (Object e) => e);
          expect(f, isA<FalloDelChat>(), reason: 'error $estado sin traducir');
          final fallo = f! as FalloDelChat;
          expect(fallo.estadoHttp, estado);
          expect(fallo.mensaje, isNotEmpty);
        }
      });
    }
  }
}
