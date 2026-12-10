import 'package:aportaya_diseno/atomos/rueda.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/fila_de_movimiento.dart';
import 'package:aportaya_diseno/moleculas/item_pasanaku.dart';
import 'package:aportaya_diseno/moleculas/riel_de_turnos.dart';
import 'package:aportaya_diseno/organismos/encabezado_de_saldo.dart';
import 'package:aportaya_diseno/organismos/panel_sorteo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

// H8.S2.M2 · peor caso (`break-ui`) de las piezas que pintan datos de grupos y dinero:
// nombres sin espacios de 120 letras, importes de doce dígitos, 60 turnos, hashes de 200
// caracteres, a 360 dp de ancho y 200 % de texto, en claro y oscuro. Datos SINTÉTICOS.
// Pasa si ninguna pieza desborda ni lanza excepción.
final _largo = 'Áñé' * 40;
final _hash = 'a1' * 100;

final _casos = <(String, Widget)>[
  (
    'ItemPasanaku · nombre largo, 60 turnos, 12 miembros',
    ItemPasanaku(
      nombre: _largo,
      rol: 'Organizás este grupo y también $_largo',
      avance: 0.5,
      estado: 'En marcha desde hace mucho tiempo',
      turnos: 60,
      cobrados: 30,
      miTurno: 59,
      miembros: [for (var i = 0; i < 12; i++) 'Persona $i $_largo'],
    ),
  ),
  (
    'FilaDeMovimiento · concepto largo, importe de doce dígitos',
    FilaDeMovimiento(
      concepto: _largo,
      monto: '999999999999.99',
      moneda: 'BOB',
      detalle: _largo,
      saldoCorrido: '999999999999.99',
    ),
  ),
  (
    'EncabezadoDeSaldo · importe de doce dígitos',
    const EncabezadoDeSaldo(
      etiqueta: 'Disponible',
      monto: '999999999999.99',
      moneda: 'BOB',
    ),
  ),
  (
    'Rueda · 120 turnos',
    const Rueda(
      turnos: 120,
      cobrados: 60,
      miTurno: 119,
      turnoActual: 60,
      diametro: 200,
    ),
  ),
  (
    'RielDeTurnos · 60 turnos',
    const RielDeTurnos(total: 60, actual: 30, mio: 60),
  ),
  (
    'PanelSorteo · hashes de 200 caracteres',
    PanelSorteo(
      pasos: [
        (
          nombre: 'Compromiso publicado',
          hash: _hash,
          cuando: 'Antes de sortear',
        ),
        (nombre: 'Semilla revelada', hash: _hash, cuando: 'Al revelar'),
      ],
      coincide: true,
      revelar: true,
    ),
  ),
  (
    'Alerta · título y detalle largos',
    Alerta(titulo: _largo, detalle: _largo * 3),
  ),
];

void main() {
  for (final brillo in Brightness.values) {
    for (final (nombre, pieza) in _casos) {
      testWidgets('$nombre · ${brillo.name} · 360 dp × 200 %', (tester) async {
        pantallaChica(tester);
        await tester.pumpWidget(conTema(pieza, brillo: brillo, escala: 2));
        await tester.pump(const Duration(seconds: 2));
        expect(tester.takeException(), isNull);
      });
    }
  }

  // Inválido: el caso que sí rompe tiene que romper, o la prueba no mide nada.
  testWidgets('el medidor detecta un desborde real', (tester) async {
    pantallaChica(tester);
    await tester.pumpWidget(
      conTema(Row(children: [Text(_largo * 5)]), escala: 2),
    );
    await tester.pump();
    expect(tester.takeException(), isA<FlutterError>());
  });
}
