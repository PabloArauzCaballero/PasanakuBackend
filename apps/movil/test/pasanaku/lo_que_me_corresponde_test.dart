import 'package:aportaya_movil/pantallas/pasanaku/reparto/acceso_a_lo_que_me_corresponde.dart';
import 'package:aportaya_movil/pantallas/pasanaku/reparto/pantalla_lo_que_me_corresponde.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

const _grupo = 'c6900000-0000-4000-8000-000000000001';

Map<String, Object?> _reparto(
  int n, {
  String tipo = 'COMPLETA_BOLSA',
  String estado = 'PENDIENTE',
  String? motivo,
}) => {
  'repartoId': 'c6900000-0000-4000-8000-0000000004$n',
  'grupoId': _grupo,
  'tipo': tipo,
  'monto': {'monto': '100.00', 'moneda': 'BOB'},
  'estado': estado,
  'motivoDeEspera': ?motivo,
  'creadoEn': '2026-12-20T12:00:00Z',
  if (estado == 'PAGADO') 'pagadoEn': '2026-12-21T15:30:00Z',
};

/// CU-215 · qué recibe cada persona y por qué. El backend es un doble con la forma del contrato.
void main() {
  void contesta(
    DioAdapter a, {
    List<Object> repartos = const [],
    List<Object> retiros = const [],
  }) => a
    ..onGet('/billetera/repartos', (s) => s.reply(200, {'items': repartos}))
    ..onGet('/grupos/mis-retiros', (s) => s.reply(200, {'items': retiros}))
    ..onGet(
      '/grupos/participaciones',
      (s) => s.reply(200, [
        {
          'grupoId': _grupo,
          'participanteId': 'c6900000-0000-4000-8000-000000000101',
          'estado': 'ACTIVO',
          'nombreDelGrupo': 'Ahorro familiar',
        },
      ]),
    );

  void alto(WidgetTester t) {
    t.view.physicalSize = const Size(412, 1800);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
  }

  testWidgets('con datos: importe, motivo y estado de cada cosa', (t) async {
    alto(t);
    final (:dio, :adaptador) = dioSimulado();
    contesta(
      adaptador,
      repartos: [
        _reparto(10, estado: 'PAGADO'),
        _reparto(11, tipo: 'DEVOLUCION', motivo: 'SIN_PLATA_EN_EL_GRUPO'),
      ],
      retiros: [
        {
          'solicitudId': 'c6900000-0000-4000-8000-000000000501',
          'grupoId': 'c6900000-0000-4000-8000-000000000009',
          'grupo': 'Los del barrio',
          'solicitadoEn': '2026-11-01T12:00:00Z',
          'estado': 'ESPERA_AL_CIERRE',
          'estimado': {'monto': '240.00', 'moneda': 'BOB'},
          'desde': '2027-02-01',
        },
      ],
    );
    await t.pumpWidget(conApp(const PantallaLoQueMeCorresponde(), dio: dio));
    await asentar(t);
    expect(find.text('Ahorro familiar'), findsNWidgets(2));
    expect(find.text('Lo que faltaba de tu bolsa'), findsOneWidget);
    expect(find.text('Bs 100,00'), findsNWidgets(2));
    expect(
      find.textContaining('todavía no hay plata suficiente'),
      findsOneWidget,
    );
    expect(find.textContaining('21 dic 2026, 11:30 (La Paz)'), findsOneWidget);
    // El importe de un retiro que espera es el máximo, no una promesa; la fecha no se corre un día.
    expect(find.text('Hasta Bs 240,00'), findsOneWidget);
    expect(find.textContaining('previsto para el 1 feb 2027'), findsOneWidget);
    expect(find.textContaining('nunca mayor'), findsOneWidget);
  });

  testWidgets('límite: la segunda página también se ve', (t) async {
    alto(t);
    final (:dio, :adaptador) = dioSimulado();
    contesta(adaptador);
    var pagina = 0;
    adaptador.onGet(
      '/billetera/repartos',
      (s) => s.replyCallback(200, (_) {
        pagina++;
        return {
          'items': [_reparto(9 + pagina, estado: 'PAGADO')],
          if (pagina == 1) 'proximo': 'c6900000-0000-4000-8000-000000000410',
        };
      }),
    );
    await t.pumpWidget(conApp(const PantallaLoQueMeCorresponde(), dio: dio));
    await asentar(t);
    expect(pagina, 2);
    expect(find.text('Bs 100,00'), findsNWidgets(2));
  });

  testWidgets('vacío: dice por qué y no deja la pantalla muda', (t) async {
    final (:dio, :adaptador) = dioSimulado();
    contesta(adaptador);
    await t.pumpWidget(conApp(const PantallaLoQueMeCorresponde(), dio: dio));
    await asentar(t);
    expect(find.text('No te queda nada por recibir'), findsOneWidget);
  });

  testWidgets(
    'inválido: si uno de los dos servicios falla no muestra media lista',
    (t) async {
      final (:dio, :adaptador) = dioSimulado();
      contesta(adaptador, repartos: [_reparto(10)]);
      adaptador.onGet(
        '/grupos/mis-retiros',
        (s) => s.reply(500, {'codigo': 'AP-X', 'trazaId': 't-9'}),
      );
      await t.pumpWidget(conApp(const PantallaLoQueMeCorresponde(), dio: dio));
      await asentar(t);
      expect(find.text('Volver a intentar'), findsOneWidget);
      expect(find.textContaining('t-9'), findsOneWidget);
      expect(find.text('Bs 100,00'), findsNothing);
    },
  );

  Future<void> acceso(WidgetTester t, void Function(DioAdapter) doble) async {
    final (:dio, :adaptador) = dioSimulado();
    doble(adaptador);
    await t.pumpWidget(
      conApp(const Scaffold(body: AccesoALoQueMeCorresponde()), dio: dio),
    );
    await asentar(t);
  }

  testWidgets('el acceso cuenta lo que falta y no aparece si no hay nada', (
    t,
  ) async {
    await acceso(
      t,
      (a) => contesta(
        a,
        repartos: [
          _reparto(10),
          _reparto(11, estado: 'PAGADO'),
        ],
      ),
    );
    expect(find.text('Hay 1 pago que todavía no llegó'), findsOneWidget);
    await t.pumpWidget(const SizedBox());
    await acceso(t, contesta);
    expect(find.textContaining('Lo que te toca'), findsNothing);
  });

  testWidgets('inválido: si no se pudo leer, el acceso sigue a la vista', (
    t,
  ) async {
    await acceso(t, (a) {
      contesta(a);
      a.onGet(
        '/billetera/repartos',
        (s) => s.reply(500, {'codigo': 'AP-X', 'trazaId': 't-9'}),
      );
    });
    expect(find.textContaining('No pudimos revisarlo'), findsOneWidget);
  });

  testWidgets('sin permiso de billetera no se ofrece algo que no puede abrir', (
    t,
  ) async {
    await acceso(t, (a) {
      contesta(a);
      a.onGet(
        '/billetera/repartos',
        (s) => s.reply(403, {'codigo': 'AP-SEG-01', 'trazaId': 't'}),
      );
    });
    expect(find.textContaining('Lo que te toca'), findsNothing);
  });
}
