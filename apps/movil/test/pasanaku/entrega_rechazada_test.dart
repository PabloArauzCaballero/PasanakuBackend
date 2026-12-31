import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_desde_contrato.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_simulado_datos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_cobrar_mi_turno.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// El banco rechazó el envío del pozo: la pantalla del cobro lo dice y qué hacer, con las
/// palabras del aviso `ENTREGA_NO_ENVIADA`. Cuerpos SINTÉTICOS con la forma del contrato.
const _titulo = 'No pudimos enviar tu entrega';

Future<void> _ver(WidgetTester t, {bool? rechazado}) async {
  t.view.physicalSize = const Size(390, 1800);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final c = {...cobroCorrecto(DateTime.utc(2026, 12, 5))};
  c['entrega'] = {
    ...c['entrega']! as Map<String, Object?>,
    'estado': 'AUTORIZADA',
    'envioRechazado': ?rechazado,
  };
  final (:dio, adaptador: _) = dioSimulado();
  await t.pumpWidget(
    conApp(
      Scaffold(
        body: SingleChildScrollView(
          child: VistaDelCobro(
            cobro: miCobroDesdeJson(c),
            ahora: DateTime.utc(2026, 12, 5),
          ),
        ),
      ),
      dio: dio,
    ),
  );
  await asentar(t);
}

void main() {
  testWidgets('correcto: rechazado por el banco, lo dice y qué hacer', (
    t,
  ) async {
    await _ver(t, rechazado: true);
    expect(find.text(_titulo), findsWidgets);
    expect(find.textContaining('sigue guardado para vos'), findsOneWidget);
    expect(find.textContaining('cambiá tu cuenta de cobro'), findsOneWidget);
    // No hay reenvío automático: el texto no lo promete, lo hace el equipo.
    expect(
      find.textContaining('nuestro equipo tiene que volver a enviar'),
      findsOneWidget,
    );
    expect(find.text('Autorizada'), findsNothing);
    expect(find.text('El banco no aceptó esta cuenta'), findsOneWidget);
    expect(
      find.byKey(const ValueKey('cambiar-cuenta-de-cobro')),
      findsOneWidget,
    );
  });

  testWidgets('límite: sin rechazo, o un servidor anterior, no lo dice', (
    t,
  ) async {
    await _ver(t, rechazado: false);
    expect(find.text(_titulo), findsNothing);
    await _ver(t);
    expect(find.text(_titulo), findsNothing);
  });
}
