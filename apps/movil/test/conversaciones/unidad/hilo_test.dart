import 'dart:async';

import 'package:aportaya_movil/pantallas/conversaciones/dominio/marcos.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/hilo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';
import '../apoyo/api_falsa.dart';
import '../apoyo/sinteticos.dart';

/// El hilo contra dos dobles declarados (regla 65): `ApiFalsa` (REST) y un
/// `StreamController` en el lugar de los marcos del canal en vivo.
void main() {
  late ApiFalsa api;
  late StreamController<MarcoDelServidor> marcos;
  late ProviderContainer c;

  setUp(() {
    api = ApiFalsa()
      ..conversacion = conversacionCon(ultimaVersion: 3)
      ..mensajes = PaginaDeMensajes(
        [mensajeSintetico(1), mensajeSintetico(2, esMio: true)],
        hayAnteriores: false,
        hayPosteriores: false,
      );
    marcos = StreamController.broadcast();
    c = ProviderContainer(
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        apiDeConversacionesProvider.overrideWithValue(api),
        marcosEnVivoProvider.overrideWithValue(marcos.stream),
      ],
    );
    addTearDown(c.dispose);
    addTearDown(marcos.close);
  });

  Future<EstadoDelHilo> cargado() async {
    c.listen(hiloProvider(conversacionSintetica), (_, _) {});
    return c.read(hiloProvider(conversacionSintetica).future);
  }

  EstadoDelHilo ahora() => c.read(hiloProvider(conversacionSintetica)).value!;
  List<int> secuencias() => ahora().mensajes.map((m) => m.secuencia).toList();

  Future<void> llega(EventoDeConversacion e) async {
    marcos.add(MarcoEvento(e));
    await pumpEventQueue();
  }

  group('correcto', () {
    test('carga y marca leído hasta el último mensaje ajeno', () async {
      final s = await cargado();
      expect(s.mensajes, hasLength(2));
      await pumpEventQueue();
      expect(api.llamadas, contains('marcarLectura:1'));
    });

    test('un evento en vivo con la versión siguiente aparece', () async {
      await cargado();
      await llega(
        evento(4, TipoEvento.mensajeNuevo, mensaje: mensajeSintetico(3)),
      );
      expect(secuencias(), [1, 2, 3]);
    });

    test('enviar: pendiente mientras espera y confirmado después', () async {
      await cargado();
      final n = c.read(hiloProvider(conversacionSintetica).notifier);
      await n.cola.enviar(tipo: TipoMensaje.texto, texto: 'nuevo');
      await pumpEventQueue();
      expect(ahora().pendientes, isEmpty);
      expect(ahora().mensajes.last.texto, 'nuevo');
    });
  });

  group('límite', () {
    test(
      'versión con hueco: pide el feed y no muestra la 5 antes que la 4',
      () async {
        await cargado();
        final cuarto = mensajeSintetico(4);
        api.feed = (
          eventos: [
            evento(4, TipoEvento.mensajeNuevo, mensaje: mensajeSintetico(3)),
          ],
          ultimaVersion: 4,
        );
        final espera = Completer<void>();
        api.antesDeResponder = espera.future;
        await llega(evento(5, TipoEvento.mensajeNuevo, mensaje: cuarto));
        expect(api.llamadas, contains('listarEventos:3'));
        expect(secuencias(), [1, 2], reason: 'la 5 espera al hueco');
        api.antesDeResponder = null;
        espera.complete();
        await pumpEventQueue();
        expect(secuencias(), [1, 2, 3, 4]);
      },
    );

    test('evento repetido se descarta', () async {
      await cargado();
      final e = evento(
        4,
        TipoEvento.mensajeNuevo,
        mensaje: mensajeSintetico(3),
      );
      await llega(e);
      await llega(e);
      expect(secuencias(), [1, 2, 3]);
    });

    test('VISTO hasta la secuencia 2 marca mis mensajes', () async {
      await cargado();
      await llega(evento(4, TipoEvento.visto, datos: {'hastaSecuencia': 2}));
      expect(ahora().mensajes.firstWhere((m) => m.esMio).visto, isTrue);
    });

    test('50 mensajes se cargan en orden', () async {
      api.mensajes = PaginaDeMensajes(
        [for (var i = 1; i <= 50; i++) mensajeSintetico(i)],
        hayAnteriores: true,
        hayPosteriores: false,
      );
      final s = await cargado();
      expect(s.mensajes, hasLength(50));
      expect(s.hayAnteriores, isTrue);
    });
  });

  group('inválido', () {
    test('hueco fuera del feed (409) → recarga por REST', () async {
      await cargado();
      api.falloDeEventos = FalloDelChat.desde(
        estado: 409,
        codigo: 'AP-CU153-02',
      );
      await llega(
        evento(9, TipoEvento.mensajeNuevo, mensaje: mensajeSintetico(9)),
      );
      await pumpEventQueue();
      expect(api.llamadas.where((l) => l == 'verConversacion'), hasLength(2));
    });

    test('evento de otra conversación no toca este hilo', () async {
      await cargado();
      marcos.add(
        MarcoEvento(
          EventoDeConversacion(
            conversacionId: 'otra',
            version: 4,
            tipo: TipoEvento.mensajeNuevo,
            mensaje: mensajeSintetico(3),
            ocurridoEn: DateTime.utc(2026),
          ),
        ),
      );
      await pumpEventQueue();
      expect(secuencias(), [1, 2]);
    });

    test(
      'envío con 409 bloqueada queda pendiente y fallido, el texto no se pierde',
      () async {
        await cargado();
        api.respuestasDeEnvio.add(
          FalloDelChat.desde(estado: 409, codigo: 'AP-CU152-01'),
        );
        final n = c.read(hiloProvider(conversacionSintetica).notifier);
        await n.cola.enviar(tipo: TipoMensaje.texto, texto: 'lo mío');
        await pumpEventQueue();
        final p = ahora().pendientes.single;
        expect(p.fallido, isTrue);
        expect(p.entrada.texto, 'lo mío');
      },
    );
  });
}
