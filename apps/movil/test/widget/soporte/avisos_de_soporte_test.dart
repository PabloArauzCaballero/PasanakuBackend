import 'dart:convert';

import 'package:aportaya_movil/infraestructura/canal_en_vivo_websocket.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/automata_de_conexion.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/avisos_de_soporte.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/fallo_de_soporte.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../conversaciones/apoyo/servidor_ws.dart';

/// ADR-075 §3 · Los avisos contra un servidor WebSocket local de verdad.
void main() {
  late ServidorWsDePrueba servidor;
  late AvisosDeSoporte avisos;
  var boletos = 0;

  AvisosDeSoporte nuevo({
    Future<String> Function()? pedir,
    Duration? silencio,
  }) => AvisosDeSoporte(
    canal: CanalEnVivoWebSocket(servidor.url),
    pedirBoleto: pedir ?? () async => 'boleto-${++boletos}',
    esperar: (_) async {},
    silencioMaximo: silencio ?? const Duration(seconds: 60),
  );
  Future<Map<String, Object?>> leer(SocketDePrueba s) async =>
      jsonDecode(await s.recibir()) as Map<String, Object?>;

  setUp(() async {
    boletos = 0;
    servidor = await ServidorWsDePrueba.levantar();
  });
  tearDown(() async {
    await avisos.cerrar();
    await servidor.apagar();
  });

  test(
    'correcto: boleto en el primer marco y no en la URL; pong; aviso',
    () async {
      avisos = nuevo()..iniciar();
      final s = await servidor.siguiente();
      expect(s.uri.toString(), isNot(contains('boleto')));
      expect(await leer(s), {'tipo': 'autenticar', 'boleto': 'boleto-1'});
      final dos = avisos.novedades.take(2).toList();
      s
        ..mandar('{"tipo":"listo","servidor":"x"}')
        ..mandar('{"tipo":"ping","n":7}')
        ..mandar('no es json')
        ..mandar('{"tipo":"evento","conversacionId":"c"}')
        ..mandar('{"tipo":"novedad_soporte","ticketId":"t1","secuencia":4}');
      expect(await leer(s), {'tipo': 'pong', 'n': 7});
      expect(await dos, [
        // El primer «listo» también avisa: lo escrito antes de conectar no se repite.
        (ticketId: null, secuencia: 0),
        (ticketId: 't1', secuencia: 4),
      ]);
    },
  );

  test(
    'límite: tras un corte usa OTRO boleto y avisa que hay que ponerse al día',
    () async {
      avisos = nuevo()..iniciar();
      final uno = await servidor.siguiente();
      await leer(uno);
      final primero = avisos.novedades.first;
      uno.mandar('{"tipo":"listo"}');
      await primero;
      final alDia = avisos.novedades.first;
      await uno.cerrar(1001);
      final dos = await servidor.siguiente();
      expect((await leer(dos))['boleto'], 'boleto-2');
      dos.mandar('{"tipo":"listo"}');
      expect((await alDia).ticketId, isNull);
    },
  );

  test('límite: sin ningún marco se da por caído y reconecta', () async {
    avisos = nuevo(silencio: const Duration(milliseconds: 80))..iniciar();
    await servidor.siguiente();
    final dos = await servidor.siguiente();
    expect((await leer(dos))['boleto'], 'boleto-2');
  });

  test('inválido: 401 al pedir boleto no insiste', () async {
    var pedidos = 0;
    avisos = nuevo(
      pedir: () async {
        pedidos++;
        throw const FalloDeSoporte('x', estadoHttp: 401);
      },
    )..iniciar();
    await pumpEventQueue();
    expect(avisos.estado, EstadoDeConexion.requiereSesion);
    expect(pedidos, 1);
  });
}
