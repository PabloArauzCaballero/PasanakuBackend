import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_desde_contrato.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_simulado_datos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_cobrar_mi_turno.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// «Tu turno está en proceso»: `enProceso` de entregas 6.3.0 y, contra un servidor anterior, la
/// fecha. Cuerpos SINTÉTICOS con la forma del contrato; la entrega está prevista el 5 de diciembre.
const _titulo = 'Tu turno está en proceso';
final _el5EnLaPaz = DateTime.utc(2026, 12, 6, 3, 59);
final _el6EnLaPaz = DateTime.utc(2026, 12, 6, 4);

MiCobro _cobro({
  String estado = 'PROGRAMADA',
  bool? enProceso,
  bool conEntrega = true,
  bool conCuenta = true,
}) {
  final c = {...cobroCorrecto(DateTime.utc(2026, 12, 5))};
  c['entrega'] = conEntrega
      ? {...c['entrega']! as Map<String, Object?>, 'estado': estado}
      : null;
  if (!conCuenta) c['cuentaDestino'] = null;
  if (enProceso != null) c['enProceso'] = enProceso;
  return miCobroDesdeJson(c);
}

Future<void> _ver(WidgetTester t, MiCobro c, DateTime ahora) async {
  t.view.physicalSize = const Size(390, 1800);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final (:dio, adaptador: _) = dioSimulado();
  await t.pumpWidget(
    conApp(
      Scaffold(
        body: SingleChildScrollView(
          child: VistaDelCobro(cobro: c, ahora: ahora),
        ),
      ),
      dio: dio,
    ),
  );
  await asentar(t);
}

void main() {
  testWidgets('correcto: el servidor lo dice y todavía no hay entrega', (
    t,
  ) async {
    await _ver(t, _cobro(conEntrega: false, enProceso: true), _el5EnLaPaz);
    expect(find.text(_titulo), findsOneWidget);
    expect(find.textContaining('Volvé a mirar mañana'), findsOneWidget);
    expect(find.textContaining('escribinos desde Ayuda'), findsOneWidget);
    expect(find.textContaining('Cuando llegue tu turno'), findsNothing);
  });

  testWidgets('límite: pasada la fecha ya no dice «Programada»', (t) async {
    await _ver(t, _cobro(), _el6EnLaPaz);
    expect(find.text(_titulo), findsOneWidget);
    expect(find.text('En proceso'), findsOneWidget);
    expect(find.textContaining('Programada'), findsNothing);
    expect(find.text('Estaba prevista para el 5 dic 2026'), findsOneWidget);
  });

  testWidgets('límite: el mismo día, hora de Bolivia, sigue programada', (
    t,
  ) async {
    await _ver(t, _cobro(), _el5EnLaPaz);
    expect(find.text(_titulo), findsNothing);
    expect(find.text('Programada para el 5 dic 2026'), findsOneWidget);
  });

  testWidgets('límite: una revisión interna se ve igual que una demora', (
    t,
  ) async {
    await _ver(
      t,
      _cobro(estado: 'BLOQUEADA_POR_VALIDACION', enProceso: true),
      _el6EnLaPaz,
    );
    expect(find.text(_titulo), findsOneWidget);
    expect(find.textContaining('revisi'), findsNothing);
    expect(find.textContaining('Estamos revisando'), findsNothing);
  });

  testWidgets('límite: sin cuenta lista, dice que falta la cuenta', (t) async {
    await _ver(t, _cobro(conCuenta: false, enProceso: true), _el5EnLaPaz);
    expect(find.text(_titulo), findsOneWidget);
    expect(
      find.textContaining('hace falta que tu cuenta de cobro'),
      findsOneWidget,
    );
    expect(find.textContaining('Volvé a mirar mañana'), findsNothing);
  });

  testWidgets('inválido: el servidor dice que no, aunque la fecha pasó', (
    t,
  ) async {
    await _ver(t, _cobro(enProceso: false), _el6EnLaPaz);
    expect(find.text(_titulo), findsNothing);
  });

  for (final estado in [
    'ENTREGADA',
    'ANULADA',
    'REVERSADA',
    'RECHAZADA_POR_BENEFICIARIO',
    'BLOQUEADA_POR_FONDO_INCOMPLETO',
  ]) {
    testWidgets('inválido: $estado ya tiene su propio aviso', (t) async {
      await _ver(t, _cobro(estado: estado), _el6EnLaPaz);
      expect(find.text(_titulo), findsNothing);
    });
  }
}
