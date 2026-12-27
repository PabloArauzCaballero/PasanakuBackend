import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:aportaya_movil/pantallas/soporte/tickets/api_de_soporte.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/fallo_de_soporte.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/textos_de_tickets.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/ticket.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../../comun.dart';

/// El adaptador REST contra los ejemplos del simulado (generados desde el OpenAPI) y con
/// los interceptores reales de la app.
Map<String, Object?> _caso(String operacion, [String escenario = 'ok']) {
  final j =
      jsonDecode(
            File(
              '../../packages/simulado/ejemplos/conversaciones/$operacion.json',
            ).readAsStringSync(),
          )
          as Map<String, Object?>;
  return (j['escenarios']! as Map)[escenario]! as Map<String, Object?>;
}

const _t = '/conversaciones/soporte/tickets';
const _uuid = '00000000-0000-4000-8000-0000000000a1';

void main() {
  late DioAdapter a;
  late ApiDeSoporteDio api;
  setUp(() {
    final s = dioSimulado();
    a = s.adaptador;
    api = ApiDeSoporteDio(s.dio);
  });
  void responde(
    void Function(String, dynamic Function(dynamic)) en,
    String ruta,
    String operacion, [
    String escenario = 'ok',
  ]) {
    final c = _caso(operacion, escenario);
    en(ruta, (s) => s.reply(c['estado']! as int, c['cuerpo']!));
  }

  Future<Ticket> abrir({String asunto = 'Mi pago'}) => api.abrirTicket(
    idCliente: _uuid,
    categoria: CategoriaDeTicket.pagos,
    asunto: asunto,
    descripcion: 'No aparece',
    referencia: const ReferenciaDeTicket('MOVIMIENTO', _uuid),
  );

  test('correcto: cada lectura del contrato se entiende', () async {
    responde(a.onGet, _t, 'listarMisTickets');
    responde(a.onGet, '$_t/x', 'verMiTicket');
    responde(a.onGet, '$_t/x/mensajes', 'listarMensajesDeMiTicket');
    responde(a.onGet, '/conversaciones/soporte/horario', 'consultarAtencion');
    responde(a.onPost, '$_t/x/cierre', 'cerrarMiTicket');
    responde(a.onPut, '$_t/x/encuesta', 'calificarMiTicket');
    responde(
      a.onPost,
      '/conversaciones/soporte/tiempo-real/boletos',
      'emitirBoletoDeSoporte',
    );
    expect((await api.listarMisTickets()).elementos, isNotEmpty);
    expect((await api.verMiTicket('x')).categoria, CategoriaDeTicket.acceso);
    final hilo = await api.listarMensajes('x');
    expect(hilo.elementos.single.adjuntoId, isNotNull);
    expect((await api.consultarAtencion()).primeraRespuestaMinutos, 1);
    expect((await api.cerrar('x')).codigo, isNotEmpty);
    expect((await api.calificar('x', 5, comentario: 'Bien')).puntaje, 1);
    expect(await api.emitirBoleto(), isNotEmpty);
  });

  test('correcto: abrir manda solo los campos del contrato', () async {
    Object? cuerpo;
    final s = dioSimulado();
    s.dio.interceptors.insert(0, _Espia((d) => cuerpo = d));
    responde(s.adaptador.onPost, _t, 'abrirTicket');
    api = ApiDeSoporteDio(s.dio);
    await abrir();
    expect(cuerpo, {
      'idCliente': _uuid,
      'categoria': 'PAGOS',
      'asunto': 'Mi pago',
      'descripcion': 'No aparece',
      'referencia': {'tipo': 'MOVIMIENTO', 'id': _uuid},
    });
  });

  test('límite: un estado y una categoría nuevos no rompen la lista', () {
    final j = {
      ..._caso('verMiTicket')['cuerpo']! as Map<String, Object?>,
      'estado': 'NUEVO',
      'categoria': 'NUEVA',
    };
    final k = Ticket.desde(j);
    expect(k.estado.texto, 'En curso');
    expect(k.categoria, CategoriaDeTicket.otro);
  });

  test(
    'inválido: el rechazo se explica en voz de la casa y sin el texto crudo',
    () async {
      responde(a.onPost, _t, 'abrirTicket', 'rechazo');
      final f = await abrir().then<Object>((v) => v, onError: (Object e) => e);
      f as FalloDeSoporte;
      expect(f.mensaje, contains('varios tickets abiertos'));
      expect(f.mensaje, isNot(contains('Demasiados')));
      expect(f.definitivo, isTrue);
    },
  );

  test('inválido: 404 ajeno, 429, 503 y contrato roto', () async {
    a
      ..onGet(
        '$_t/x',
        (s) => s.reply(404, {
          'codigo': 'AP-VAL-05',
          'mensaje': 'x',
          'trazaId': 't',
        }),
      )
      ..onPost(
        '$_t/x/cierre',
        (s) => s.reply(429, {
          'codigo': 'AP-CU160-04',
          'mensaje': 'x',
          'trazaId': 't',
        }),
      )
      ..onGet(
        _t,
        (s) => s.reply(503, {
          'codigo': 'AP-GW-503',
          'mensaje': 'x',
          'trazaId': 't',
        }),
      )
      ..onPost(
        '/conversaciones/soporte/tiempo-real/boletos',
        (s) => s.reply(201, {'otra': 1}),
      );
    Future<FalloDeSoporte> falla(Future<Object?> f) async =>
        await f.then<Object?>((v) => v, onError: (Object e) => e)
            as FalloDeSoporte;
    final ajeno = await falla(api.verMiTicket('x'));
    expect(ajeno.mensaje, 'No encontramos ese ticket entre los tuyos.');
    final limite = await falla(api.cerrar('x'));
    expect(limite.definitivo, isFalse, reason: 'esperar y repetir es válido');
    final caido = await falla(api.listarMisTickets());
    expect(caido.definitivo, isFalse);
    expect(caido.mensaje, contains('no está disponible'));
    await expectLater(api.emitirBoleto(), throwsFormatException);
  });

  test(
    'la app usa todas las operaciones de la persona, y ninguna del operador',
    () {
      final dePersona = <Object?>{};
      final ejemplos = Directory(
        '../../packages/simulado/ejemplos/conversaciones',
      ).listSync().whereType<File>();
      for (final archivo in ejemplos) {
        final j =
            jsonDecode(archivo.readAsStringSync()) as Map<String, Object?>;
        final ruta = j['ruta']! as String;
        if (ruta.startsWith('/conversaciones/soporte/') &&
            !ruta.contains('/atencion/')) {
          dePersona.add(j['operacion']);
        }
      }
      expect(dePersona, {
        'consultarAtencion',
        'abrirTicket',
        'listarMisTickets',
        'verMiTicket',
        'escribirEnMiTicket',
        'listarMensajesDeMiTicket',
        'subirAdjuntoAMiTicket',
        'verAdjuntoDeMiTicket',
        'marcarLeidoMiTicket',
        'cerrarMiTicket',
        'calificarMiTicket',
        'emitirBoletoDeSoporte',
      });
      final adaptador = File(
        'lib/pantallas/soporte/tickets/api_de_soporte.dart',
      ).readAsStringSync();
      expect(adaptador, isNot(contains('/atencion')));
    },
  );

  test('correcto: escribir, foto (bytes, con su Accept) y lectura', () async {
    responde(a.onPost, '$_t/x/mensajes', 'escribirEnMiTicket');
    responde(a.onPost, '$_t/x/adjuntos', 'subirAdjuntoAMiTicket');
    a.onGet(
      '$_t/x/adjuntos/y',
      (s) => s.reply(200, Uint8List.fromList([255, 216, 255])),
    );
    a.onPost('$_t/x/lectura', (s) => s.reply(204, null));
    expect(
      (await api.escribir('x', idCliente: _uuid, texto: 'a')).secuencia,
      1,
    );
    expect(await api.subirFoto('x', [1]), isNotEmpty);
    expect(await api.verFoto('x', 'y'), [255, 216, 255]);
    await api.marcarLeido('x', 3);
  });

  test('la referencia de la URL se valida: un enlace roto no la inventa', () {
    ReferenciaDeTicket? de(String? tipo, String? id) =>
        ReferenciaDeTicket.deLaUrl({
          'referenciaTipo': ?tipo,
          'referenciaId': ?id,
        });
    expect(de('MOVIMIENTO', _uuid)?.id, _uuid);
    expect(de('PERSONA', _uuid), isNull);
    expect(de('MOVIMIENTO', '1 OR 1=1'), isNull);
    expect(de(null, _uuid), isNull);
    expect(de('GRUPO', null), isNull);
  });

  test('el horario se dice en palabras', () {
    AtencionDeSoporte h(List<String> d, int m, {bool abierto = true}) =>
        AtencionDeSoporte(
          dias: d,
          desde: '08:00',
          hasta: '18:00',
          abiertoAhora: abierto,
          primeraRespuestaMinutos: m,
        );
    expect(
      TextosDeTickets.horario(h(['LUNES', 'MARTES', 'MIERCOLES'], 60)),
      'Atendemos de lunes a miércoles, de 08:00 a 18:00.',
    );
    expect(
      TextosDeTickets.horario(h(['LUNES', 'MIERCOLES', 'VIERNES'], 60)),
      contains('lunes, miércoles y viernes'),
    );
    expect(TextosDeTickets.horario(h(['SABADO'], 60)), contains('de sábado,'));
    expect(
      TextosDeTickets.cuandoContesta(h(['LUNES'], 30)),
      contains('30 minutos'),
    );
    expect(
      TextosDeTickets.cuandoContesta(h(['LUNES'], 60)),
      contains('1 hora'),
    );
    expect(
      TextosDeTickets.cuandoContesta(h(['LUNES'], 480, abierto: false)),
      allOf(contains('8 horas'), contains('Ahora está cerrado')),
    );
  });
}

class _Espia extends Interceptor {
  _Espia(this.ver);
  final void Function(Object?) ver;
  @override
  void onRequest(RequestOptions o, RequestInterceptorHandler h) {
    ver(o.data);
    h.next(o);
  }
}
