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

/// Reproducciones de la revisión R0 de #640 (R0-A, R0-B) contra los dobles
/// declarados (regla 65): `ApiFalsa` y un `StreamController` de marcos.
void main() {
  late ApiFalsa api;
  late StreamController<MarcoDelServidor> marcos;
  late ProviderContainer c;
  late List<Completer<void>> esperas;

  setUp(() {
    api = ApiFalsa()
      ..conversacion = conversacionCon(ultimaVersion: 3)
      ..mensajes = PaginaDeMensajes(
        [mensajeSintetico(1), mensajeSintetico(2, esMio: true)],
        hayAnteriores: false,
        hayPosteriores: false,
      );
    marcos = StreamController.broadcast();
    esperas = [];
    c = ProviderContainer(
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        apiDeConversacionesProvider.overrideWithValue(api),
        marcosEnVivoProvider.overrideWithValue(marcos.stream),
        esperaDeReintentoProvider.overrideWithValue((_) {
          final e = Completer<void>();
          esperas.add(e);
          return e.future;
        }),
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
  Hilo hilo() => c.read(hiloProvider(conversacionSintetica).notifier);

  test(
    'R0-A: el POST se cae pero el servidor lo guardó; el eco del socket '
    'con el mismo idCliente saca el pendiente y corta el reintento',
    () async {
      await cargado();
      api.respuestasDeEnvio.add(FalloDelChat.desde(estado: null));
      unawaited(hilo().cola.enviar(tipo: TipoMensaje.texto, texto: 'hola'));
      await pumpEventQueue();
      expect(ahora().pendientes, hasLength(1), reason: 'esperando reintento');
      final idCliente = api.enviados.single.idCliente;

      marcos.add(
        MarcoEvento(
          evento(
            4,
            TipoEvento.mensajeNuevo,
            mensaje: mensajeSintetico(
              3,
              esMio: true,
              extra: {'idCliente': idCliente},
            ),
          ),
        ),
      );
      await pumpEventQueue();
      expect(ahora().pendientes, isEmpty);
      expect(
        ahora().mensajes.where((m) => m.idCliente == idCliente),
        hasLength(1),
      );

      // Vence la espera del reintento: no hay un segundo POST.
      for (final e in esperas) {
        e.complete();
      }
      await pumpEventQueue();
      expect(api.enviados, hasLength(1));
      expect(ahora().pendientes, isEmpty);
    },
  );

  test('R0-A límite: el POST responde con fallo DESPUÉS del eco; el pendiente '
      'no reaparece como «no se envió»', () async {
    await cargado();
    final respuesta = Completer<void>();
    api.antesDeEnviar = respuesta.future;
    api.respuestasDeEnvio.add(FalloDelChat.desde(estado: 409));
    unawaited(hilo().cola.enviar(tipo: TipoMensaje.texto, texto: 'hola'));
    await pumpEventQueue();
    final idCliente = api.enviados.single.idCliente;
    marcos.add(
      MarcoEvento(
        evento(
          4,
          TipoEvento.mensajeNuevo,
          mensaje: mensajeSintetico(
            3,
            esMio: true,
            extra: {'idCliente': idCliente},
          ),
        ),
      ),
    );
    await pumpEventQueue();
    respuesta.complete();
    await pumpEventQueue();
    expect(ahora().pendientes, isEmpty);
  });
}
