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

PaginaDeMensajes _pagina(int desde, int hasta, {required bool hayAnteriores}) =>
    PaginaDeMensajes(
      [for (var i = desde; i <= hasta; i++) mensajeSintetico(i)],
      hayAnteriores: hayAnteriores,
      hayPosteriores: false,
    );

/// Revisión R0 de #640, hallazgo 6: la paginación por cursor (lista) y por
/// `antesDeSecuencia` (hilo), con 3 páginas, contra el doble declarado.
void main() {
  late ApiFalsa api;
  late ProviderContainer c;

  setUp(() {
    api = ApiFalsa()..conversacion = conversacionCon(ultimaVersion: 30);
    c = ProviderContainer(
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        apiDeConversacionesProvider.overrideWithValue(api),
        marcosEnVivoProvider.overrideWithValue(
          const Stream<MarcoDelServidor>.empty(),
        ),
      ],
    );
    addTearDown(c.dispose);
  });

  group('hilo', () {
    final h = hiloProvider(conversacionSintetica);
    List<int> secuencias() =>
        c.read(h).value!.mensajes.map((m) => m.secuencia).toList();

    setUp(() {
      api.paginasDeMensajes
        ..[null] = _pagina(21, 30, hayAnteriores: true)
        ..[21] = _pagina(11, 20, hayAnteriores: true)
        ..[11] = _pagina(1, 10, hayAnteriores: false);
    });

    test('correcto: 3 páginas, en orden y sin repetidos', () async {
      c.listen(h, (_, _) {});
      await c.read(h.future);
      expect(await c.read(h.notifier).cargarAnteriores(), isNull);
      expect(await c.read(h.notifier).cargarAnteriores(), isNull);
      expect(secuencias(), [for (var i = 1; i <= 30; i++) i]);
      expect(c.read(h).value!.hayAnteriores, isFalse);
      expect(
        api.llamadas,
        containsAllInOrder([
          'listarMensajes',
          'listarMensajes:antes=21',
          'listarMensajes:antes=11',
        ]),
      );
    });

    test(
      'límite: sin anteriores no pide nada; dos pedidos a la vez = uno',
      () async {
        c.listen(h, (_, _) {});
        await c.read(h.future);
        await Future.wait([
          c.read(h.notifier).cargarAnteriores(),
          c.read(h.notifier).cargarAnteriores(),
        ]);
        expect(
          api.llamadas.where((l) => l == 'listarMensajes:antes=21'),
          hasLength(1),
        );
        await c.read(h.notifier).cargarAnteriores();
        final pedidos = api.llamadas.length;
        await c.read(h.notifier).cargarAnteriores();
        expect(api.llamadas, hasLength(pedidos));
      },
    );

    test(
      'inválido: si la página falla, se devuelve el fallo y lo cargado queda',
      () async {
        c.listen(h, (_, _) {});
        await c.read(h.future);
        api.falloGeneral = FalloDelChat.desde(estado: 503);
        final f = await c.read(h.notifier).cargarAnteriores();
        expect(f?.motivo, MotivoDelFallo.servicioNoDisponible);
        expect(secuencias(), [for (var i = 21; i <= 30; i++) i]);
        expect(c.read(h).value!.hayAnteriores, isTrue);
      },
    );

    test(
      'límite: una página que no trae nada más viejo deja de pedir',
      () async {
        api.paginasDeMensajes[21] = _pagina(21, 30, hayAnteriores: true);
        c.listen(h, (_, _) {});
        await c.read(h.future);
        await c.read(h.notifier).cargarAnteriores();
        expect(c.read(h).value!.hayAnteriores, isFalse);
        expect(secuencias(), [for (var i = 21; i <= 30; i++) i]);
      },
    );
  });

  group('lista', () {
    PaginaDeConversaciones pagina(List<String> ids, String? proximo) =>
        PaginaDeConversaciones([
          for (final id in ids) conversacionCon(id: id),
        ], proximoCursor: proximo);

    setUp(() {
      api.paginasDeLista
        ..[null] = pagina(['a', 'b'], 'k2')
        ..['k2'] = pagina(['c', 'd'], 'k3')
        ..['k3'] = pagina(['e'], null);
    });

    List<String> ids() => c
        .read(listaDeChatsProvider)
        .value!
        .elementos
        .map((x) => x.conversacionId)
        .toList();

    test('correcto: 3 páginas por cursor', () async {
      c.listen(listaDeChatsProvider, (_, _) {});
      await c.read(listaDeChatsProvider.future);
      expect(await c.read(listaDeChatsProvider.notifier).cargarMas(), isNull);
      expect(await c.read(listaDeChatsProvider.notifier).cargarMas(), isNull);
      expect(ids(), ['a', 'b', 'c', 'd', 'e']);
      expect(c.read(listaDeChatsProvider).value!.proximoCursor, isNull);
      expect(
        api.llamadas,
        containsAllInOrder([
          'listarMisConversaciones',
          'listarMisConversaciones:k2',
          'listarMisConversaciones:k3',
        ]),
      );
    });

    test(
      'inválido: si la página falla, lo cargado queda y el cursor sigue',
      () async {
        c.listen(listaDeChatsProvider, (_, _) {});
        await c.read(listaDeChatsProvider.future);
        api.falloGeneral = FalloDelChat.desde(estado: 503);
        expect(
          await c.read(listaDeChatsProvider.notifier).cargarMas(),
          isNotNull,
        );
        expect(ids(), ['a', 'b']);
        expect(c.read(listaDeChatsProvider).value!.proximoCursor, 'k2');
      },
    );
  });
}
