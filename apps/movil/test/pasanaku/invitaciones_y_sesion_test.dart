import 'dart:async';

import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/cu69_invitar_al_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/memoria_de_la_sesion.dart';
import 'package:aportaya_movil/proveedores/idempotencia.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'servidor_de_invitaciones.dart';

/// Los teléfonos invitados no pasan de una sesión a otra, y cada rechazo «no se hizo» suelta la
/// clave. El servidor es el doble de `servidor_de_invitaciones.dart`.
const _tel = '+59170000002';

void main() {
  late Sesion sesion;

  Future<ProviderContainer> armar(ServidorDeInvitaciones servidor) async {
    sesion = await sesionActivaDePrueba();
    final (:dio, adaptador: _) = dioSimulado();
    dio.interceptors.add(servidor);
    final c = ProviderContainer(
      retry: (_, _) => null,
      overrides: [
        sesionProvider.overrideWithValue(sesion),
        dioProvider.overrideWithValue(dio),
      ],
    );
    addTearDown(c.dispose);
    await c.read(invitarAlGrupoProvider.future);
    return c;
  }

  Future<void> invitar(ProviderContainer c) => c
      .read(invitarAlGrupoProvider.notifier)
      .enviar(
        grupoId: ServidorDeInvitaciones.grupo,
        telefonoInvitado: _tel,
        canal: EntradaInvitacionCanalEnum.ENLACE,
        nombreSugerido: 'Del trabajo',
      );

  Future<void> cambiarDePersona() async {
    await sesion.cerrar();
    await sesion.abrir(acceso: 'otro-token-sintetico');
  }

  String loRecordado(ProviderContainer c) => [
    c.read(idempotenciaProvider),
    c.read(pedidosDeInvitacionProvider),
    c.read(invitacionesHechasProvider),
  ].join('\n');

  test('correcto: la clave en duda no lleva el teléfono ni el nombre, y al '
      'cambiar la sesión no queda ninguno', () async {
    final s = ServidorDeInvitaciones(alInvitar: [(0, ''), null]);
    final c = await armar(s);
    await invitar(c);

    final claves = '${c.read(idempotenciaProvider)}';
    expect(claves, contains(s.claves.single), reason: 'sigue en duda');
    expect(claves, isNot(contains('70000002')));
    expect(claves, isNot(contains('Del trabajo')));

    await cambiarDePersona();
    expect(loRecordado(c), isNot(contains('70000002')));
    expect(loRecordado(c), isNot(contains('Del trabajo')));
  });

  test('límite: la invitación hecha se olvida al cambiar la sesión, y las '
      'claves de otras operaciones quedan', () async {
    final c = await armar(ServidorDeInvitaciones());
    final pago = c.read(idempotenciaProvider.notifier).claveDe('pago');
    await invitar(c);
    expect(c.read(invitacionesHechasProvider), hasLength(1));

    await cambiarDePersona();
    expect(c.read(invitacionesHechasProvider), isEmpty);
    expect(c.read(idempotenciaProvider.notifier).claveDe('pago'), pago);
  });

  for (final (nombre, respuesta) in [
    ('creada', null),
    ('rechazada', (422, 'AP-CU69-09')),
  ]) {
    test('inválido: si la sesión cambia mientras se espera, la respuesta '
        '($nombre) no se guarda ni se muestra', () async {
      final s = ServidorDeInvitaciones(alInvitar: [respuesta])
        ..espera = Completer<void>();
      final c = await armar(s);
      final envio = invitar(c);
      await pumpEventQueue();
      expect(s.telefonos, [_tel], reason: 'el pedido ya salió');

      await cambiarDePersona();
      expect(await c.read(invitarAlGrupoProvider.future), isNull);
      s.espera!.complete();
      await envio;

      expect(loRecordado(c), isNot(contains('70000002')));
      final estado = c.read(invitarAlGrupoProvider);
      expect(estado.hasError, isFalse);
      expect(estado.isLoading, isFalse);
      expect(estado.value, isNull);
    });
  }

  for (final (codigo, suelta) in [
    ('AP-CU69-01', true),
    ('AP-CU69-03', true),
    ('AP-CU69-05', true),
    ('AP-CU69-07', true),
    ('AP-CU69-08', true),
    ('AP-CU69-09', true),
    ('AP-CU69-17', true),
    ('AP-CU69-06', false),
  ]) {
    test('$codigo ${suelta ? 'suelta' : 'conserva'} la clave', () async {
      final s = ServidorDeInvitaciones(alInvitar: [(422, codigo), null]);
      final c = await armar(s);
      await invitar(c);
      await invitar(c);
      expect(s.claves, hasLength(2));
      expect(s.claves[1] == s.claves[0], !suelta);
    });
  }
}
