import 'dart:async';

import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_simulado.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/proveedores_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/puerto_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_cobrar_mi_turno.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// R3-03: «Lista para recibir» SOLO con `disponible == true` de `consultarDisponibilidad`.
/// El doble (cuenta verificada con `disponibleDesde` ya pasado según el reloj local) controla
/// la respuesta de la disponibilidad, para probar que la fecha local no decide nada.
const _grupo = 'c6900000-0000-4000-8000-0000000000f1';
final _ahora = DateTime.utc(2026, 12, 1, 15);

class _DisponibilidadControlada extends CobroSimulado {
  _DisponibilidadControlada()
    : super(EscenarioDelCobro.correcto, ahora: _ahora);
  final pedidos = <Completer<DisponibilidadDeCuenta>>[];

  @override
  Future<DisponibilidadDeCuenta> disponibilidad(String cuentaId) {
    final c = Completer<DisponibilidadDeCuenta>();
    pedidos.add(c);
    return c.future;
  }
}

DisponibilidadDeCuenta _respuesta({required bool disponible}) =>
    DisponibilidadDeCuenta(
      disponible: disponible,
      restanteSegundos: disponible ? 0 : 3600,
      motivo: disponible ? 'Disponible' : 'Ventana de enfriamiento',
    );

Future<_DisponibilidadControlada> _montar(WidgetTester tester) async {
  tester.view.physicalSize = const Size(390, 1600);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final puerto = _DisponibilidadControlada();
  final (:dio, adaptador: _) = dioSimulado();
  await tester.pumpWidget(
    conApp(
      const PantallaCobrarMiTurno(grupoId: _grupo),
      dio: dio,
      extra: [
        puertoDelCobroProvider.overrideWithValue(puerto),
        relojDeSesionProvider.overrideWithValue(() => _ahora),
      ],
    ),
  );
  await tester.pump();
  await tester.pump();
  return puerto;
}

void main() {
  testWidgets('cargando: «Comprobando…», nunca «Lista para recibir»', (
    tester,
  ) async {
    final p = await _montar(tester);
    expect(p.pedidos, hasLength(1));
    expect(
      find.text('Comprobando si tu cuenta ya puede recibir'),
      findsOneWidget,
    );
    expect(find.text('Lista para recibir'), findsNothing);
  });

  testWidgets(
    'correcto: solo `disponible == true` pinta «Lista para recibir»',
    (tester) async {
      final p = await _montar(tester);
      p.pedidos.single.complete(_respuesta(disponible: true));
      await asentar(tester);
      expect(find.text('Lista para recibir'), findsOneWidget);
    },
  );

  testWidgets(
    'límite: el servidor dice que no aunque la fecha local ya pasó → espera',
    (tester) async {
      final p = await _montar(tester);
      p.pedidos.single.complete(_respuesta(disponible: false));
      await asentar(tester);
      expect(find.text('Espera de seguridad'), findsOneWidget);
      expect(find.text('Lista para recibir'), findsNothing);
    },
  );

  testWidgets(
    'inválido: falla la consulta → aviso con reintento, sin «Lista»',
    (tester) async {
      final p = await _montar(tester);
      p.pedidos.single.completeError(StateError('doble: 503'));
      await asentar(tester);
      expect(
        find.text('No pudimos comprobar si tu cuenta ya puede recibir'),
        findsOneWidget,
      );
      expect(find.text('Lista para recibir'), findsNothing);
      await tester.ensureVisible(find.text('Volver a intentar'));
      await tester.tap(find.text('Volver a intentar'));
      await tester.pump();
      expect(p.pedidos, hasLength(2));
      p.pedidos.last.complete(_respuesta(disponible: true));
      await asentar(tester);
      expect(find.text('Lista para recibir'), findsOneWidget);
    },
  );
}
