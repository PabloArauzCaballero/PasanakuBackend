import 'dart:async';

import 'package:aportaya_movil/pantallas/soporte/tickets/avisos_de_soporte.dart';
import 'package:aportaya_movil/pantallas/soporte/tickets/proveedores.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';
import 'apoyo.dart';

/// CU-160 · la lista se pone al día sola sin perder lo que la persona ya abrió.
void main() {
  late ApiFalsa api;
  late StreamController<Novedad> avisos;
  late ProviderContainer c;

  Future<MisTickets> abrir() async {
    c = ProviderContainer(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        apiDeSoporteProvider.overrideWithValue(api),
        avisosDeSoporteProvider.overrideWithValue(avisos.stream),
      ],
    )..listen(misTicketsProvider, (_, _) {});
    addTearDown(c.dispose);
    await c.read(misTicketsProvider.future);
    return c.read(misTicketsProvider.notifier);
  }

  List<String> ids() => [
    for (final t in c.read(misTicketsProvider).value!.elementos) t.id,
  ];

  setUp(() {
    avisos = StreamController.broadcast();
    api = ApiFalsa()
      ..tickets = [ticketDePrueba(id: 'a'), ticketDePrueba(id: 'b')]
      ..masTickets = [ticketDePrueba(id: 'c'), ticketDePrueba(id: 'd')]
      ..cursor = 'c1';
  });

  test(
    'correcto: un aviso sube lo que cambió y conserva las páginas',
    () async {
      final lista = await abrir();
      await lista.cargarMas();
      expect(ids(), ['a', 'b', 'c', 'd']);
      api.tickets = [
        ticketDePrueba(id: 'd', noLeidos: 1),
        ticketDePrueba(id: 'a'),
      ];
      avisos.add((ticketId: 'd', secuencia: 2));
      await pumpEventQueue();
      expect(ids(), ['d', 'a', 'b', 'c']);
      final s = c.read(misTicketsProvider).value!;
      expect(s.elementos.first.noLeidos, 1);
      expect(s.proximoCursor, isNull, reason: 'ya se había llegado al final');
    },
  );

  test('límite: lo que cambió durante la primera carga no se pierde', () async {
    api.alListarTickets = () {
      api.alListarTickets = null;
      api.tickets = [ticketDePrueba(id: 'nuevo'), ...api.tickets];
      avisos.add((ticketId: null, secuencia: 0));
    };
    await abrir();
    await pumpEventQueue();
    expect(ids(), ['nuevo', 'a', 'b']);
  });

  test('inválido: si ponerse al día falla, queda lo que se veía', () async {
    await abrir();
    api.fallas['listar'] = sinRed;
    avisos.add((ticketId: null, secuencia: 0));
    await pumpEventQueue();
    expect(c.read(misTicketsProvider).hasError, isFalse);
    expect(ids(), ['a', 'b']);
  });
}
