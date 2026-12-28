import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/acceso_al_aporte.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligaciones_por_api.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligaciones_simuladas.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/tarjeta_de_aporte.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// UX-M-01 (camino a pagar), UX-M-02 (la cuota se lee del servidor) y UX-M-10 (un solo
/// estado). La cuota se lee con el cliente generado de `aportes.yaml` 1.1.0 (B-39): contra el
/// DOBLE declarado del puerto en tres niveles y contra `dioSimulado` (doble del gateway) para
/// los 404. Datos sintéticos.
const _participante = 'd8d1380c-0000-4000-8000-000000000001';

Future<List<String>> _montar(
  WidgetTester tester,
  Widget hijo,
  Dio dio, {
  List<Override> extra = const [],
}) async {
  tester.view.physicalSize = const Size(390, 900);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final visitadas = <String>[];
  final enrutador = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (c, s) => Scaffold(body: hijo),
      ),
      GoRoute(
        path: '/pasanaku/obligaciones/:id/aportar',
        builder: (c, s) {
          visitadas.add(s.uri.toString());
          return const Scaffold(body: Text('destino'));
        },
      ),
    ],
  );
  await tester.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
        ...extra,
      ],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: enrutador,
      ),
    ),
  );
  await asentar(tester);
  return visitadas;
}

void main() {
  group('acceso al aporte', () {
    testWidgets(
      'correcto: monto y vencimiento del servidor, abre esa cuota sin monto en la URL',
      (tester) async {
        final (:dio, adaptador: _) = dioSimulado();
        final visitadas = await _montar(
          tester,
          const AccesoAlAporte(participanteId: _participante),
          dio,
          extra: [
            puertoDeObligacionesProvider.overrideWithValue(
              ObligacionesSimuladas(EscenarioDeObligaciones.correcto),
            ),
          ],
        );
        expect(
          find.text('Aportar Bs 500,00 · vence el 5 dic 2026'),
          findsOneWidget,
        );
        // R3-14: la consecuencia, con la fecha real del servidor.
        expect(
          find.text(
            'Si no la pagás hasta el 5 dic 2026, la cuota queda vencida.',
          ),
          findsOneWidget,
        );
        await tester.tap(find.byKey(const ValueKey('aportar-cuota')));
        await tester.pumpAndSettle();
        expect(visitadas, [
          '/pasanaku/obligaciones/$obligacionSintetica/aportar',
        ]);
      },
    );

    testWidgets(
      'límite: antes de empezar dice cuándo se abren y no las busca',
      (tester) async {
        // Sin ruta simulada: pedir la cuota daría un error y otro motivo.
        final (:dio, adaptador: _) = dioSimulado();
        await _montar(
          tester,
          const AccesoAlAporte(participanteId: _participante, sinEmpezar: true),
          dio,
        );
        final b = tester.widget<Boton>(find.byType(Boton));
        expect(b.onPressed, isNull);
        expect(
          b.motivoDeBloqueo,
          'Las cuotas se abren cuando el grupo empieza',
        );
      },
    );

    testWidgets('límite: sin cuotas abiertas no se dibuja ningún botón', (
      tester,
    ) async {
      final (:dio, adaptador: _) = dioSimulado();
      await _montar(
        tester,
        const AccesoAlAporte(participanteId: _participante),
        dio,
        extra: [
          puertoDeObligacionesProvider.overrideWithValue(
            ObligacionesSimuladas(EscenarioDeObligaciones.sinCuotas),
          ),
        ],
      );
      expect(find.byType(Boton), findsNothing);
    });

    testWidgets(
      'inválido: 404 del contrato → apagado con «No encontramos esa cuota»',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/aportes/participantes/$_participante/obligaciones-abiertas',
          (s) => s.reply(404, null),
          queryParameters: {'limite': 20},
        );
        await _montar(
          tester,
          const AccesoAlAporte(participanteId: _participante),
          dio,
        );
        final b = tester.widget<Boton>(find.byType(Boton));
        expect(b.onPressed, isNull);
        expect(b.motivoDeBloqueo, 'No encontramos esa cuota');
        expect(find.textContaining('queda vencida'), findsNothing);
      },
    );

    testWidgets(
      'inválido (doble del gateway): la ruta no existe (AP-VAL-05) y se ve apagado con motivo',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/aportes/participantes/$_participante/obligaciones-abiertas',
          (s) => s.reply(404, {'codigo': 'AP-VAL-05', 'trazaId': 't'}),
          queryParameters: {'limite': 20},
        );
        await _montar(
          tester,
          const AccesoAlAporte(participanteId: _participante),
          dio,
        );
        final b = tester.widget<Boton>(find.byType(Boton));
        expect(b.onPressed, isNull);
        expect(b.motivoDeBloqueo, 'Todavía no podemos leer tu cuota');
      },
    );
  });

  group('estado único de mi aporte (UX-M-10)', () {
    EstadoDelParticipante estado({
      required bool alDia,
      String deuda = '0.00',
      String porAportar = '0.00',
    }) => EstadoDelParticipante.fromJson({
      'alDia': alDia,
      'totalAportado': '500.00',
      'deudaVigente': deuda,
      'porAportar': porAportar,
      'obligacionesAbiertas': porAportar == '0.00' ? 0 : 1,
      'moneda': 'BOB',
    });

    testWidgets('«al día» con cuota por pagar ya no dice «Al día»', (
      tester,
    ) async {
      final (:dio, adaptador: _) = dioSimulado();
      await _montar(
        tester,
        TarjetaDeAporte(e: estado(alDia: true, porAportar: '4.44')),
        dio,
      );
      expect(find.text('Al día'), findsNothing);
      expect(find.text('Tenés una cuota por pagar'), findsOneWidget);
      expect(find.text('Estás al día'), findsNothing);
    });

    testWidgets('R3-14: con cuota por pagar «Por aportar» sale una sola vez', (
      tester,
    ) async {
      final (:dio, adaptador: _) = dioSimulado();
      await _montar(
        tester,
        TarjetaDeAporte(e: estado(alDia: true, porAportar: '500.00')),
        dio,
      );
      expect(find.text('Por aportar este período'), findsOneWidget);
    });

    testWidgets(
      'límite: con deuda, la cifra es la deuda y la fila suma lo por aportar',
      (tester) async {
        final (:dio, adaptador: _) = dioSimulado();
        await _montar(
          tester,
          TarjetaDeAporte(
            e: estado(alDia: false, deuda: '500.00', porAportar: '500.00'),
          ),
          dio,
        );
        expect(find.text('Deuda vigente con el grupo'), findsOneWidget);
        expect(find.text('Por aportar este período'), findsOneWidget);
      },
    );

    testWidgets('con deuda manda la deuda; sin nada pendiente, al día', (
      tester,
    ) async {
      final (:dio, adaptador: _) = dioSimulado();
      await _montar(
        tester,
        Column(
          children: [
            TarjetaDeAporte(e: estado(alDia: false, deuda: '500.00')),
            TarjetaDeAporte(e: estado(alDia: true)),
          ],
        ),
        dio,
      );
      expect(find.text('Con deuda vigente'), findsOneWidget);
      expect(find.text('Al día'), findsOneWidget);
    });
  });

  test('la cuota del contrato se interpreta sin pasar por double', () {
    final o = obligacionDesdeJson({
      'obligacionId': 'o',
      'grupoId': 'g',
      'periodoId': 'p',
      'tipo': 'APORTE_PERIODICO',
      'pendiente': {'monto': '0.10', 'moneda': 'BOB'},
      'estado': 'PAGADO_PARCIAL',
      'vence': '2026-12-05',
    });
    expect(o.pendiente.monto, '0.10');
    expect(o.pagada, isFalse);
  });
}
