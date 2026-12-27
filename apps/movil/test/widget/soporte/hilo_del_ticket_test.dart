import 'dart:async';
import 'dart:io';

import 'package:aportaya_movil/pantallas/soporte/tickets/avisos_de_soporte.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/fallo_de_soporte.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/hilo_del_ticket.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/proveedores.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/ticket.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';
import 'apoyo.dart';

void main() {
  late ApiFalsa api;
  late StreamController<Novedad> avisos;
  late ProviderContainer c;
  var bytes = <int>[1, 2, 3];
  var leer = () => bytes;
  final proveedor = hiloDelTicketProvider(idTicket);

  Future<HiloDelTicket> abrir() async {
    c = ProviderContainer(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        apiDeSoporteProvider.overrideWithValue(api),
        avisosDeSoporteProvider.overrideWithValue(avisos.stream),
        leerFotoProvider.overrideWithValue((_) async => leer()),
      ],
    )..listen(proveedor, (_, _) {});
    addTearDown(c.dispose);
    await c.read(proveedor.future);
    return c.read(proveedor.notifier);
  }

  List<int> secuencias() => [
    for (final m in c.read(proveedor).value!.mensajes) m.secuencia,
  ];

  setUp(() {
    api = ApiFalsa();
    avisos = StreamController.broadcast();
    bytes = [1, 2, 3];
    leer = () => bytes;
  });

  test('correcto: un aviso trae solo lo que falta y marca leído', () async {
    await abrir();
    api.mensajes = [...api.mensajes, mensajeDePrueba(2, mio: false)];
    avisos.add((ticketId: idTicket, secuencia: 2));
    await pumpEventQueue();
    expect(secuencias(), [1, 2]);
    expect(api.llamadas, containsAllInOrder(['mensajes despues=1', 'leido 2']));
  });

  test('un aviso de otro ticket no pide nada', () async {
    await abrir();
    final antes = api.llamadas.length;
    avisos.add((ticketId: 'otro', secuencia: 9));
    await pumpEventQueue();
    expect(api.llamadas, hasLength(antes));
  });

  test(
    'límite: lo escrito entre la primera lectura y la conexión no se pierde',
    () async {
      api.alListarMensajes = () {
        api.alListarMensajes = null;
        // Ya se respondió la página, y recién ahora queda lista la conexión.
        api.mensajes = [...api.mensajes, mensajeDePrueba(2, mio: false)];
        avisos.add((ticketId: null, secuencia: 0));
      };
      await abrir();
      await pumpEventQueue();
      expect(secuencias(), [1, 2]);
    },
  );

  test('límite: al reconectar trae TODAS las páginas perdidas', () async {
    await abrir();
    api
      ..porPagina = 2
      ..mensajes = [for (var i = 1; i <= 6; i++) mensajeDePrueba(i)];
    avisos.add((ticketId: null, secuencia: 0));
    await pumpEventQueue();
    expect(secuencias(), [1, 2, 3, 4, 5, 6]);
  });

  test(
    'límite: si soporte escribió antes que mi mensaje, el hueco se llena',
    () async {
      final hilo = await abrir();
      api.mensajes = [...api.mensajes, mensajeDePrueba(2, mio: false)];
      api.fallas['ver'] = sinRed; // el primer refresco no llega a terminar
      await hilo.enviar(texto: 'mío');
      await pumpEventQueue();
      expect(secuencias(), [1, 3]);
      avisos.add((ticketId: idTicket, secuencia: 3));
      await pumpEventQueue();
      expect(secuencias(), [1, 2, 3]);
    },
  );

  test(
    'reintentar lo mismo usa el mismo idCliente y no sube la foto dos veces',
    () async {
      final hilo = await abrir();
      api.fallas['escribir'] = sinRed;
      await expectLater(
        hilo.enviar(texto: 'hola', rutaDeFoto: '/f.jpg'),
        throwsA(isA<FalloDeSoporte>()),
      );
      await hilo.enviar(texto: 'hola', rutaDeFoto: '/f.jpg');
      expect(api.idsDeCliente.toSet(), hasLength(1));
      expect(api.subidas, 1);
      await hilo.enviar(texto: 'hola', rutaDeFoto: '/f.jpg');
      expect(api.idsDeCliente.toSet(), hasLength(2), reason: 'es otro mensaje');
    },
  );

  test('inválido: una foto de más de 10 MB no sale del teléfono', () async {
    bytes = List.filled(topeDeFotoEnBytes + 1, 0);
    final hilo = await abrir();
    await expectLater(
      hilo.enviar(rutaDeFoto: '/f.jpg'),
      throwsA(
        isA<FalloDeSoporte>().having(
          (f) => f.mensaje,
          'mensaje',
          contains('10 MB'),
        ),
      ),
    );
    expect(api.llamadas, isNot(contains('subir')));
  });

  test('inválido: la foto ya no está en el teléfono: se dice', () async {
    final hilo = await abrir();
    leer = () => throw const FileSystemException('no existe');
    await expectLater(
      hilo.enviar(texto: 'hola', rutaDeFoto: '/tmp/x.jpg'),
      throwsA(isA<FileSystemException>()),
    );
    expect(api.llamadas, isNot(contains('escribir')));
  });

  test('inválido: que falle marcar leído no rompe el hilo', () async {
    api.fallas['leido'] = sinRed;
    await abrir();
    await pumpEventQueue();
    expect(c.read(proveedor).value!.ticket.estado, EstadoDeTicket.abierto);
  });
}
