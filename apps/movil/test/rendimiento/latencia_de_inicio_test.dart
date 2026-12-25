import 'dart:io';

import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'red_simulada.dart';

const _cuenta = '334cc0fa-e284-49fa-82e3-7570015d12af';
const _usuario = '00000000-0000-4000-8000-0000000000a1';
const _grupos = 6;

String _id(String familia, int i) =>
    '00000000-0000-4000-8000-0000$familia${i.toString().padLeft(4, '0')}';

RedSimulada _red({int grupos = _grupos}) => RedSimulada({
  RegExp(r'^/billetera/cuentas/propia$'): (_) =>
      (200, {'cuentaId': _cuenta, 'moneda': 'BOB', 'estado': 'ACTIVA'}),
  RegExp(r'/saldo$'): (_) => (
    200,
    {
      'cuentaId': _cuenta,
      'disponible': {'monto': '350.00', 'moneda': 'BOB'},
      'retenido': {'monto': '0.00', 'moneda': 'BOB'},
      'alCorteDe': '2026-12-25T12:00:00Z',
    },
  ),
  RegExp(r'/movimientos$'): (_) =>
      (200, {'cuentaId': _cuenta, 'movimientos': <Object>[]}),
  RegExp(r'^/grupos/participaciones$'): (_) => (
    200,
    [
      for (var i = 0; i < grupos; i++)
        {
          'participanteId': _id('aaaa', i),
          'grupoId': _id('bbbb', i),
          'estado': 'ACTIVO',
          'nombreDelGrupo': 'Grupo $i',
        },
    ],
  ),
  RegExp(r'/obligaciones-abiertas$'): (o) {
    final i = int.parse(o.path.split('/')[3].substring(32));
    return (
      200,
      {
        'items': [
          {
            'obligacionId': _id('cccc', i),
            'grupoId': _id('bbbb', i),
            'periodoId': _id('dddd', i),
            'tipo': 'APORTE_PERIODICO',
            'pendiente': {'monto': '${100 + i}.00', 'moneda': 'BOB'},
            'estado': 'PENDIENTE',
            // La que vence primero es la del ÚLTIMO grupo: hay que leerlos todos.
            'vence': '2027-01-${(28 - i).toString().padLeft(2, '0')}',
          },
        ],
      },
    );
  },
});

/// Avanza el reloj falso de a 10 ms hasta que [visible] aparezca; devuelve los ms virtuales.
Future<int> _hasta(WidgetTester t, RedSimulada red, Finder visible) async {
  while (visible.evaluate().isEmpty) {
    if (red.ahora > 10000) fail('no apareció en 10 s: $visible');
    red.ahora += 10;
    await t.pump(const Duration(milliseconds: 10));
  }
  return red.ahora;
}

void main() {
  testWidgets('latencia de Inicio: llamadas y tiempo hasta la próxima cuota', (
    t,
  ) async {
    t.view.physicalSize = const Size(412, 1600);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final red = _red();
    final sesion = await sesionConUsuario(_usuario);
    await t.pumpWidget(
      conApp(
        const PantallaDeSaldo(),
        dio: red.dio(sesion),
        movimientoReducido: true,
        extra: [sesionProvider.overrideWithValue(sesion)],
      ),
    );
    final saldo = await _hasta(
      t,
      red,
      find.bySemanticsLabel(RegExp(r'^Saldo disponible: ')),
    );
    final cuota = await _hasta(
      t,
      red,
      find.byKey(const ValueKey('inicio-aportar')),
    );
    for (var i = 0; i < 100; i++) {
      red.ahora += 10;
      await t.pump(const Duration(milliseconds: 10));
    }
    final inicioMovimientos = red.llamadas
        .firstWhere((l) => l.ruta.endsWith('/movimientos'))
        .inicio;
    final porRuta = <String, int>{};
    for (final l in red.llamadas) {
      final r = l.ruta.replaceAll(RegExp(r'[0-9a-f]{8}-[0-9a-f-]{27}'), '{id}');
      porRuta.update('${l.metodo} $r', (n) => n + 1, ifAbsent: () => 1);
    }
    final informe = StringBuffer()
      ..writeln('red simulada: ${red.demora.inMilliseconds} ms por llamada')
      ..writeln('grupos: $_grupos')
      ..writeln('llamadas: ${red.llamadas.length}')
      ..writeln('saldo a la vista: $saldo ms')
      ..writeln('movimientos pedidos a los: $inicioMovimientos ms')
      ..writeln('próxima cuota a la vista: $cuota ms')
      ..writeln('máximo en vuelo: ${red.maximoEnVuelo}');
    for (final e in porRuta.entries) {
      informe.writeln('  ${e.value} × ${e.key}');
    }
    final destino = Platform.environment['AY_LATENCIA'];
    if (destino != null) {
      // Solo medir (también sirve para medir una versión anterior).
      File(destino).writeAsStringSync('$informe');
      return;
    }
    expect(red.veces(r'/participaciones$'), 1, reason: '$informe');
    expect(red.veces(r'/obligaciones-abiertas$'), _grupos, reason: '$informe');
    // Participaciones (1 viaje) y seis grupos de a cuatro (2 viajes): 450 ms y un cuadro o dos.
    expect(cuota, lessThanOrEqualTo(500), reason: '$informe');
    expect(inicioMovimientos, lessThanOrEqualTo(180), reason: '$informe');
  });
}
