import 'dart:async';
import 'dart:convert';

import 'package:aportaya_movil/dominio/puertos/canal_en_vivo.dart';
import 'package:aportaya_movil/infraestructura/canal_en_vivo_websocket.dart';
import 'package:aportaya_movil/pantallas/conversaciones/datos/conductor_del_canal.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/automata_de_conexion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/fallos.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/marcos.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/ejemplos.dart';
import '../apoyo/servidor_ws.dart';

class _Http401 implements ConEstadoHttp {
  @override
  int? get estadoHttp => 401;
}

Map<String, Object?> _json(String t) => jsonDecode(t) as Map<String, Object?>;

/// Un `evento` del protocolo con el `EventoDeConversacion` del ejemplo del simulado.
String _evento(int version) => jsonEncode({
  'tipo': 'evento',
  ...((cuerpo('listarEventosDeConversacion')['elementos']! as List).first
      as Map<String, Object?>),
  'version': version,
});

/// L3.S1.M5 — marcos del protocolo, puerto `CanalEnVivo`, adaptador
/// `web_socket_channel` contra un servidor WebSocket local y el conductor del
/// autómata. Tres niveles (regla 65).
void main() {
  late ServidorWsDePrueba servidor;
  late List<String> boletos;
  late ConductorDelCanal conductor;
  var reanudar = <({String conversacionId, int version})>[];

  ConductorDelCanal nuevo({
    ObtenerBoleto? pedir,
    Duration silencio = const Duration(seconds: 60),
  }) {
    var n = 0;
    return ConductorDelCanal(
      canal: CanalEnVivoWebSocket(servidor.url),
      pedirBoleto:
          pedir ??
          () async {
            final b = 'boleto-${++n}'.padRight(43, 'x');
            boletos.add(b);
            return b;
          },
      reanudar: () => reanudar,
      esperar: (_) async {},
      silencioMaximo: silencio,
    );
  }

  Future<EstadoDeConexion> estado(EstadoDeConexion buscado) => conductor.estados
      .firstWhere((e) => e == buscado)
      .timeout(const Duration(seconds: 5));

  setUp(() async {
    servidor = await ServidorWsDePrueba.levantar();
    boletos = [];
    reanudar = [(conversacionId: 'c-1', version: 40)];
  });

  tearDown(() async {
    await conductor.cerrarDelTodo();
    await servidor.apagar();
  });

  group('correcto', () {
    test(
      'primer marco: autenticar con boleto y reanudar; la URL no lleva boleto',
      () async {
        conductor = nuevo()..iniciar();
        final s = await servidor.siguiente();
        final primero = _json(await s.recibir());
        expect(primero.keys, unorderedEquals(['tipo', 'boleto', 'reanudar']));
        expect(primero['tipo'], 'autenticar');
        expect(primero['boleto'], boletos.single);
        expect(primero['reanudar'], [
          {'conversacionId': 'c-1', 'version': 40},
        ]);
        expect(s.uri.query, isEmpty);
        final listo = estado(EstadoDeConexion.listo);
        s.mandar(
          '{"tipo":"listo","usuarioId":"u","servidor":"aportaya.chat.v1"}',
        );
        await listo;
      },
    );

    test('ping → pong con el mismo n; evento y ack se publican', () async {
      conductor = nuevo()..iniciar();
      final s = await servidor.siguiente();
      await s.recibir();
      final marcos = conductor.marcos.take(3).toList();
      s
        ..mandar(
          '{"tipo":"listo","usuarioId":"u","servidor":"aportaya.chat.v1"}',
        )
        ..mandar('{"tipo":"ping","n":12}');
      expect(_json(await s.recibir()), {'tipo': 'pong', 'n': 12});
      s
        ..mandar(_evento(41))
        ..mandar(
          '{"tipo":"ack","idCliente":"i","mensajeId":"m","secuencia":58,"version":91,"repetido":true}',
        );
      final r = await marcos.timeout(const Duration(seconds: 5));
      expect(r[0], isA<MarcoListo>());
      expect((r[1] as MarcoEvento).evento.version, 41);
      expect((r[2] as MarcoAck).repetido, isTrue);
      expect(conductor.enviar(MarcosDelCliente.leido('c-1', 57)), isTrue);
      expect(_json(await s.recibir())['tipo'], 'leido');
    });

    test('codificar: solo los campos del protocolo', () {
      conductor = nuevo();
      expect(_json(MarcosDelCliente.escribiendo('c')).keys, [
        'tipo',
        'conversacionId',
      ]);
      expect(
        _json(
          MarcosDelCliente.enviar('c', {
            'idCliente': 'i',
            'tipo': 'TEXTO',
            'texto': 'hola',
          }),
        ).keys,
        ['tipo', 'conversacionId', 'mensaje'],
      );
    });
  });

  group('límite', () {
    test('reanudar se corta en 200 conversaciones', () {
      final muchas = [
        for (var i = 0; i < 250; i++) (conversacionId: 'c$i', version: i),
      ];
      final r =
          _json(MarcosDelCliente.autenticar('b', muchas))['reanudar']! as List;
      expect(r, hasLength(200));
      conductor = nuevo();
    });

    test('marco de tipo desconocido no rompe el canal', () async {
      conductor = nuevo()..iniciar();
      final s = await servidor.siguiente();
      await s.recibir();
      final primero = conductor.marcos.first;
      s
        ..mandar('{"tipo":"novedad_v1_1","x":1}')
        ..mandar(
          '{"tipo":"listo","usuarioId":"u","servidor":"aportaya.chat.v1"}',
        );
      expect(
        await primero.timeout(const Duration(seconds: 5)),
        isA<MarcoListo>(),
      );
    });

    test(
      '1001 (despliegue): reconecta ya con boleto nuevo y reanuda',
      () async {
        conductor = nuevo()..iniciar();
        final s1 = await servidor.siguiente();
        await s1.recibir();
        s1.mandar(
          '{"tipo":"listo","usuarioId":"u","servidor":"aportaya.chat.v1"}',
        );
        await estado(EstadoDeConexion.listo);
        reanudar = [(conversacionId: 'c-1', version: 44)];
        await s1.cerrar(1001);
        final s2 = await servidor.siguiente();
        final auth = _json(await s2.recibir());
        expect(boletos, hasLength(2));
        expect(boletos[0], isNot(boletos[1]));
        expect(auth['boleto'], boletos[1]);
        expect((auth['reanudar']! as List).single, {
          'conversacionId': 'c-1',
          'version': 44,
        });
      },
    );

    test('4429 con 7 s indicados espera eso', () async {
      final esperas = <Duration>[];
      conductor = ConductorDelCanal(
        canal: CanalEnVivoWebSocket(servidor.url),
        pedirBoleto: () async => 'b' * 43,
        reanudar: () => const [],
        esperar: (d) async => esperas.add(d),
      )..iniciar();
      final s = await servidor.siguiente();
      await s.recibir();
      await s.cerrar(4429, '7');
      await servidor.siguiente();
      expect(esperas, [const Duration(seconds: 7)]);
    });
  });

  group('vigilancia del silencio (R0 #8)', () {
    const silencio = Duration(milliseconds: 300);

    test(
      'correcto: sin ningún marco en el plazo cierra con 4000 y reconecta',
      () async {
        conductor = nuevo(silencio: silencio)..iniciar();
        final s1 = await servidor.siguiente();
        await s1.recibir();
        expect(
          await s1.cerradoPorElCliente.timeout(const Duration(seconds: 5)),
          4000,
        );
        final s2 = await servidor.siguiente();
        expect(_json(await s2.recibir())['boleto'], boletos.last);
        expect(boletos, hasLength(2), reason: 'boleto nuevo en la reconexión');
      },
    );

    test(
      'límite: cada marco reinicia el plazo y el socket sigue abierto',
      () async {
        conductor = nuevo(silencio: const Duration(milliseconds: 600))
          ..iniciar();
        final s = await servidor.siguiente();
        await s.recibir();
        for (var n = 1; n <= 6; n++) {
          s.mandar('{"tipo":"ping","n":$n}');
          await s.recibir(); // el pong: el conductor atendió ese marco
          await Future<void>.delayed(const Duration(milliseconds: 200));
        }
        expect(
          s.codigoDeCierre,
          isNull,
          reason: '1,2 s con un ping cada 0,2 s',
        );
        expect(boletos, hasLength(1));
      },
    );

    test(
      'inválido: tras detener() la vigilancia no reabre el socket',
      () async {
        conductor = nuevo(silencio: silencio)..iniciar();
        final s = await servidor.siguiente();
        await s.recibir();
        await conductor.detener();
        await s.cerradoPorElCliente.timeout(const Duration(seconds: 5));
        await Future<void>.delayed(silencio * 2);
        expect(boletos, hasLength(1));
      },
    );
  });

  group('inválido', () {
    test('marco ilegible se ignora y el socket sigue', () async {
      conductor = nuevo()..iniciar();
      final s = await servidor.siguiente();
      await s.recibir();
      final primero = conductor.marcos.first;
      s
        ..mandar('no es json')
        ..mandar('[1,2]')
        ..mandar('{"sin":"tipo"}')
        ..mandar(
          '{"tipo":"listo","usuarioId":"u","servidor":"aportaya.chat.v1"}',
        );
      expect(
        await primero.timeout(const Duration(seconds: 5)),
        isA<MarcoListo>(),
      );
    });

    test('4401: pide otro boleto y reabre', () async {
      conductor = nuevo()..iniciar();
      final s1 = await servidor.siguiente();
      await s1.recibir();
      await s1.cerrar(4401);
      final s2 = await servidor.siguiente();
      expect(_json(await s2.recibir())['boleto'], boletos.last);
      expect(boletos, hasLength(2));
    });

    test('boleto con 401 → requiere sesión, sin socket', () async {
      conductor = nuevo(pedir: () async => throw _Http401());
      final fin = estado(EstadoDeConexion.requiereSesion);
      conductor.iniciar();
      await fin;
    });

    test('1009 (marco grande) → espera y reconecta', () async {
      conductor = nuevo()..iniciar();
      final s1 = await servidor.siguiente();
      await s1.recibir();
      final espera = estado(EstadoDeConexion.esperandoReintento);
      await s1.cerrar(1009);
      await espera;
      await servidor.siguiente();
    });

    test('4403 → sin acceso y no reconecta', () async {
      conductor = nuevo()..iniciar();
      final s = await servidor.siguiente();
      await s.recibir();
      final fin = estado(EstadoDeConexion.sinAcceso);
      await s.cerrar(4403);
      await fin;
      expect(boletos, hasLength(1));
    });

    test('subprotocolo distinto → no se usa el socket', () async {
      await servidor.apagar();
      servidor = await ServidorWsDePrueba.levantar(aceptaSubprotocolo: false);
      await expectLater(
        CanalEnVivoWebSocket(servidor.url).conectar(),
        throwsA(isA<CanalNoDisponible>()),
      );
      conductor = nuevo();
    });

    test('red caída (puerto cerrado) → esperando reintento', () async {
      final url = servidor.url;
      await servidor.apagar();
      conductor = ConductorDelCanal(
        canal: CanalEnVivoWebSocket(url),
        pedirBoleto: () async => 'b' * 43,
        reanudar: () => const [],
        esperar: (_) => Completer<void>().future,
      );
      final espera = estado(EstadoDeConexion.esperandoReintento);
      conductor.iniciar();
      await espera;
      servidor = await ServidorWsDePrueba.levantar();
    });
  });
}
