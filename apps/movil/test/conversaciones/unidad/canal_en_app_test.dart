import 'dart:async';
import 'dart:convert';

import 'package:aportaya_movil/infraestructura/canal_en_vivo_websocket.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/canal.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/hilo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';
import '../apoyo/api_falsa.dart';
import '../apoyo/servidor_ws.dart';
import '../apoyo/sinteticos.dart';

/// El hilo de la app con el canal real (`web_socket_channel`) contra un servidor
/// WebSocket local que cumple `tiempo-real-v1.md` (doble declarado, regla 65), y
/// el REST contra `ApiFalsa`. No es el servicio `conversaciones` real.
void main() {
  group('urlDelCanal', () {
    test('https → wss, conserva el prefijo y no lleva query', () {
      expect(
        urlDelCanal('https://api.ejemplo.invalid/api/v1?x=1').toString(),
        'wss://api.ejemplo.invalid/api/v1/conversaciones/tiempo-real',
      );
    });
    test('http → ws (desarrollo) y barra final', () {
      expect(
        urlDelCanal('http://10.0.2.2:8080/api/v1/').toString(),
        'ws://10.0.2.2:8080/api/v1/conversaciones/tiempo-real',
      );
    });
  });

  test(
    'el hilo recibe en vivo: autenticar con boleto, listo y evento',
    () async {
      final servidor = await ServidorWsDePrueba.levantar();
      addTearDown(servidor.apagar);
      final api = ApiFalsa()
        ..conversacion = conversacionCon(ultimaVersion: 3)
        ..mensajes = PaginaDeMensajes(
          [mensajeSintetico(1), mensajeSintetico(2)],
          hayAnteriores: false,
          hayPosteriores: false,
        );
      final c = ProviderContainer(
        overrides: [
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          apiDeConversacionesProvider.overrideWithValue(api),
          canalEnVivoProvider.overrideWithValue(
            CanalEnVivoWebSocket(servidor.url),
          ),
        ],
      );
      addTearDown(c.dispose);
      c.listen(hiloProvider(conversacionSintetica), (_, _) {});
      await c.read(hiloProvider(conversacionSintetica).future);

      final s = await servidor.siguiente();
      final primero = jsonDecode(await s.recibir()) as Map<String, Object?>;
      expect(primero['tipo'], 'autenticar');
      expect(primero['boleto'], 'b' * 43);
      expect(api.llamadas, contains('emitirBoleto'));

      s
        ..mandar(
          '{"tipo":"listo","usuarioId":"u","servidor":"aportaya.chat.v1"}',
        )
        ..mandar(
          jsonEncode({
            'tipo': 'evento',
            'conversacionId': conversacionSintetica,
            'version': 4,
            'tipoEvento': 'MENSAJE_NUEVO',
            'mensajeId': 'm3',
            'mensaje': mensajeSinteticoJson(3, texto: 'llegó en vivo'),
            'ocurridoEn': '2026-12-05T11:00:00Z',
          }),
        );
      final llegado = Completer<EstadoDelHilo>();
      c.listen(hiloProvider(conversacionSintetica), (_, v) {
        final e = v.value;
        if (e != null && e.mensajes.length == 3 && !llegado.isCompleted) {
          llegado.complete(e);
        }
      });
      final e = await llegado.future.timeout(const Duration(seconds: 5));
      expect(e.mensajes.last.texto, 'llegó en vivo');
    },
  );
}
