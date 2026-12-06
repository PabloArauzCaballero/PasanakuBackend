import 'package:aportaya_movil/pantallas/conversaciones/datos/api_de_conversaciones_dio.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../../comun.dart';
import '../apoyo/ejemplos.dart';

/// Adaptador REST contra el doble declarado (regla 65): el `Dio` de la app con sus
/// interceptores reales (`dioSimulado`) y respuestas tomadas de los ejemplos del
/// simulado generados desde `conversaciones.yaml` 0.1.0. No es el servicio real.
const _c = '31cd63ac-b4f2-42e4-853f-a148e6c02690';
const _m = 'd80f49db-3118-40ff-8917-29240927aada';

Map<String, Object> _error(String codigo) => {
  'codigo': codigo,
  'mensaje': 'texto del servidor que la app no muestra',
  'trazaId': 'traza-sintetica',
};

void main() {
  late DioAdapter adaptador;
  late ApiDeConversaciones api;

  setUp(() {
    final (:dio, adaptador: a) = dioSimulado();
    adaptador = a;
    api = ApiDeConversacionesDio(dio);
  });

  Future<FalloDelChat> fallo(Future<Object?> Function() f) async {
    try {
      await f();
    } on FalloDelChat catch (e) {
      return e;
    }
    fail('se esperaba FalloDelChat');
  }

  group('correcto', () {
    test('listar mis conversaciones lee la página del contrato', () async {
      adaptador.onGet(
        '/conversaciones',
        (s) => s.reply(200, cuerpo('listarMisConversaciones')),
      );
      final p = await api.listarMisConversaciones();
      expect(p.elementos, isNotEmpty);
      expect(p.elementos.first.nombreSocio, isNotEmpty);
    });

    test(
      'enviar manda solo los campos del contrato y lee el mensaje',
      () async {
        const entrada = EntradaMensaje(
          idCliente: 'ac20f8c2-3f5f-493e-837f-51fceb80a200',
          tipo: TipoMensaje.texto,
          texto: 'hola',
        );
        adaptador.onPost(
          '/conversaciones/$_c/mensajes',
          (s) => s.reply(201, cuerpo('enviarMensaje')),
          data: {
            'idCliente': 'ac20f8c2-3f5f-493e-837f-51fceb80a200',
            'tipo': 'TEXTO',
            'texto': 'hola',
          },
        );
        final m = await api.enviarMensaje(_c, entrada);
        expect(m.idCliente, entrada.idCliente);
      },
    );

    test('boleto, eventos y visto global', () async {
      adaptador
        ..onPost(
          '/conversaciones/tiempo-real/boletos',
          (s) => s.reply(201, cuerpo('emitirBoletoDeTiempoReal')),
        )
        ..onGet(
          '/conversaciones/$_c/eventos',
          (s) => s.reply(200, cuerpo('listarEventosDeConversacion')),
          queryParameters: {'desdeVersion': 3},
        )
        ..onGet(
          '/conversaciones/preferencias',
          (s) => s.reply(200, {'vistoDesactivadoGlobal': true}),
        );
      expect((await api.emitirBoleto()).length, greaterThanOrEqualTo(43));
      expect((await api.listarEventos(_c, 3)).eventos, isNotEmpty);
      expect(await api.verVistoGlobalDesactivado(), isTrue);
    });
  });

  group('límite', () {
    test('lista vacía no es error', () async {
      adaptador.onGet(
        '/conversaciones',
        (s) => s.reply(200, {'elementos': <Object>[]}),
      );
      final p = await api.listarMisConversaciones();
      expect(p.elementos, isEmpty);
      expect(p.proximoCursor, isNull);
    });

    test('quitar reacción y borrar responden 204 sin cuerpo', () async {
      adaptador
        ..onDelete(
          '/conversaciones/$_c/mensajes/$_m/reaccion',
          (s) => s.reply(204, null),
        )
        ..onPost(
          '/conversaciones/$_c/mensajes/$_m/borrado',
          (s) => s.reply(204, null),
          data: {'alcance': 'PARA_TODOS'},
        );
      await api.quitarReaccion(_c, _m);
      await api.borrarMensaje(_c, _m, AlcanceDeBorrado.paraTodos);
    });
  });

  group('inválido', () {
    final casos = <(String, int, Map<String, Object>?, MotivoDelFallo)>[
      ('409 bloqueada', 409, _error('AP-CU152-01'), MotivoDelFallo.bloqueada),
      (
        '422 adjunto',
        422,
        _error('AP-CU152-03'),
        MotivoDelFallo.adjuntoNoAdmitido,
      ),
      ('413 archivo grande', 413, null, MotivoDelFallo.adjuntoNoAdmitido),
      ('404 BOLA', 404, null, MotivoDelFallo.noEncontrada),
      ('503 sin código', 503, null, MotivoDelFallo.servicioNoDisponible),
      (
        'código desconocido',
        418,
        _error('AP-CU999-99'),
        MotivoDelFallo.desconocido,
      ),
    ];
    for (final (nombre, estado, cuerpoError, motivo) in casos) {
      test('$nombre → $motivo', () async {
        adaptador.onPost(
          '/conversaciones/$_c/mensajes',
          (s) => s.reply(estado, cuerpoError),
          data: Matchers.any,
        );
        final f = await fallo(
          () => api.enviarMensaje(
            _c,
            const EntradaMensaje(idCliente: 'x', tipo: TipoMensaje.texto),
          ),
        );
        expect(f.motivo, motivo);
        expect(f.estadoHttp, estado);
      });
    }

    test('429 con Retry-After trae la espera', () async {
      adaptador.onPost(
        '/conversaciones/$_c/mensajes',
        (s) => s.reply(
          429,
          _error('AP-CU152-05'),
          headers: {
            Headers.contentTypeHeader: [Headers.jsonContentType],
            'retry-after': ['7'],
          },
        ),
        data: Matchers.any,
      );
      final f = await fallo(
        () => api.enviarMensaje(
          _c,
          const EntradaMensaje(idCliente: 'x', tipo: TipoMensaje.texto),
        ),
      );
      expect(f.motivo, MotivoDelFallo.limiteDeEnvio);
      expect(f.reintentarEn, const Duration(seconds: 7));
      expect(f.motivo.reintentable, isTrue);
    });

    test('red caída → sinRed, sin estado', () async {
      adaptador.onGet(
        '/conversaciones',
        (s) => s.throws(
          0,
          DioException.connectionError(
            requestOptions: RequestOptions(path: '/conversaciones'),
            reason: 'sin red',
          ),
        ),
      );
      final f = await fallo(api.listarMisConversaciones);
      expect(f.motivo, MotivoDelFallo.sinRed);
      expect(f.estadoHttp, isNull);
    });

    test('401 → sesión vencida (el conductor no reconecta)', () async {
      adaptador.onPost(
        '/conversaciones/tiempo-real/boletos',
        (s) => s.reply(401, null),
      );
      final f = await fallo(api.emitirBoleto);
      expect(f.motivo, MotivoDelFallo.sesionVencida);
      expect(f.estadoHttp, 401);
    });

    test('respuesta que rompe el contrato falla, no se pinta a medias', () {
      adaptador.onGet('/conversaciones', (s) => s.reply(200, {'otraCosa': 1}));
      expect(api.listarMisConversaciones, throwsFormatException);
    });
  });
}
