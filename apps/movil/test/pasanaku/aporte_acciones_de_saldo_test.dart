import 'dart:async';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/billetera/tarjeta_de_proximo_aporte.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligacion_abierta.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligaciones_por_api.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proxima_cuota.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/textos_de_compromisos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/mis_grupos.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// R3-15: «Aportar» de la billetera: un solo pedido, abre la cuota que vence primero, y aviso
/// cuando no se pudo leer. Y la
/// búsqueda de la próxima cuota sobre el cliente generado contra `dioSimulado` (DOBLE
/// declarado del gateway). Datos SINTÉTICOS.
const _o = '00000000-0000-4000-8000-0000000000b1';

Map<String, dynamic> _cuota({String vence = '2026-12-05', String id = _o}) => {
  'obligacionId': id,
  'grupoId': '00000000-0000-4000-8000-0000000000f1',
  'periodoId': '00000000-0000-4000-8000-0000000000e1',
  'tipo': 'APORTE_PERIODICO',
  'pendiente': {'monto': '500.00', 'moneda': 'BOB'},
  'estado': 'PENDIENTE',
  'vence': vence,
};

Future<List<String>> _montar(
  WidgetTester tester, {
  Dio? dio,
  List<Override> extra = const [],
}) async {
  final visitadas = <String>[];
  GoRoute destino(String path, {String? name}) => GoRoute(
    path: path,
    name: name,
    builder: (c, s) {
      visitadas.add(s.uri.toString());
      return Scaffold(body: Text('destino ${s.uri}'));
    },
  );
  final enrutador = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (c, s) => const Scaffold(body: TarjetaDeProximoAporte()),
      ),
      destino('/pasanaku/obligaciones/:id/aportar'),
      destino('/pasanaku/mi-estado', name: 'pasanaku.miEstado'),
    ],
  );
  await tester.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        if (dio != null) dioProvider.overrideWithValue(dio),
        misGruposProvider.overrideWith(
          (ref) async => [
            GrupoMio.desdeJson(const {
              'grupoId': '00000000-0000-4000-8000-0000000000f1',
              'participanteId': 'p1',
              'estado': 'ACTIVO',
            }),
          ],
        ),
        ...extra,
      ],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: enrutador,
      ),
    ),
  );
  await tester.pump();
  return visitadas;
}

void main() {
  // «Aportar» dejó las acciones rápidas (2026-12-25): los mismos tres casos, en su tarjeta.
  group('R3-15 · Aportar desde la billetera', () {
    final aportar = find.byKey(const ValueKey('inicio-aportar'));

    testWidgets(
      'correcto: mientras busca no hay botón; con la cuota, un pedido y abre esa cuota',
      (tester) async {
        final listo = Completer<ObligacionAbierta?>();
        var pedidos = 0;
        final visitadas = await _montar(
          tester,
          extra: [
            proximaCuotaProvider.overrideWith((ref) {
              pedidos++;
              return listo.future;
            }),
          ],
        );
        expect(aportar, findsNothing);
        listo.complete(obligacionDesdeJson(_cuota()));
        await tester.pumpAndSettle();
        await tester.tap(aportar);
        await tester.pumpAndSettle();
        expect(pedidos, 1);
        expect(visitadas, ['/pasanaku/obligaciones/$_o/aportar']);
      },
    );

    testWidgets('límite: sin cuotas lo dice, sin botón', (tester) async {
      final visitadas = await _montar(
        tester,
        extra: [proximaCuotaProvider.overrideWith((ref) async => null)],
      );
      await tester.pumpAndSettle();
      expect(find.text(TextosDeCompromisos.alDiaTitulo), findsOneWidget);
      expect(aportar, findsNothing);
      expect(visitadas, isEmpty);
    });

    testWidgets('inválido: si no se pudo leer, avisa y deja reintentar', (
      tester,
    ) async {
      final visitadas = await _montar(
        tester,
        extra: [
          proximaCuotaProvider.overrideWith(
            (ref) async => throw const CuotaIlegible(),
          ),
        ],
      );
      await tester.pumpAndSettle();
      expect(find.text(TextosDeCompromisos.noSeLeyo), findsOneWidget);
      expect(find.text(TextosDeCompromisos.reintentar), findsOneWidget);
      expect(aportar, findsNothing);
      expect(visitadas, isEmpty);
    });
  });

  group('próxima cuota sobre aportes.yaml 1.1.0', () {
    Future<ObligacionAbierta?> leer(Dio dio) async {
      final c = ProviderContainer(
        retry: (_, _) => null,
        overrides: [
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(dio),
        ],
      );
      addTearDown(c.dispose);
      final sub = c.listen(proximaCuotaProvider, (_, _) {});
      addTearDown(sub.close);
      return c.read(proximaCuotaProvider.future);
    }

    Map<String, dynamic> part(String id) => {
      'grupoId': 'g-$id',
      'participanteId': id,
      'estado': 'ACTIVO',
    };

    test(
      'correcto: la que vence primero entre grupos; primera página con límite 20',
      () async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/grupos/participaciones',
          (s) => s.reply(200, [part('p1'), part('p2')]),
        );
        adaptador.onGet(
          '/aportes/participantes/p1/obligaciones-abiertas',
          (s) => s.reply(200, {
            'items': [_cuota(vence: '2026-12-20', id: 'tarde')],
          }),
          queryParameters: {'limite': limiteDeCuotasAbiertas},
        );
        adaptador.onGet(
          '/aportes/participantes/p2/obligaciones-abiertas',
          (s) => s.reply(200, {
            'items': [_cuota(vence: '2026-12-05', id: 'pronto')],
            'proximoDespuesDe': '2026-12-05',
            'proximoDespuesDeId': 'pronto',
          }),
          queryParameters: {'limite': limiteDeCuotasAbiertas},
        );
        final c = await leer(dio);
        expect(c?.obligacionId, 'pronto');
      },
    );

    test(
      'límite: un 404 de una participación es «nada que pagar ahí»',
      () async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/grupos/participaciones',
          (s) => s.reply(200, [part('p1')]),
        );
        adaptador.onGet(
          '/aportes/participantes/p1/obligaciones-abiertas',
          (s) => s.reply(404, null),
          queryParameters: {'limite': limiteDeCuotasAbiertas},
        );
        expect(await leer(dio), isNull);
      },
    );

    test(
      'inválido: una página fuera de contrato es falla, no «sin cuotas»',
      () async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/grupos/participaciones',
          (s) => s.reply(200, [part('p1')]),
        );
        adaptador.onGet(
          '/aportes/participantes/p1/obligaciones-abiertas',
          (s) => s.reply(200, {
            'items': [_cuota()..remove('pendiente')],
          }),
          queryParameters: {'limite': limiteDeCuotasAbiertas},
        );
        await expectLater(leer(dio), throwsA(isA<CuotaIlegible>()));
      },
    );

    test(
      'límite: seis grupos, de a cuatro a la vez, y uno que falla no tapa a los otros',
      () async {
        final puerto = _PuertoLento(falla: {'p3'});
        final c = ProviderContainer(
          retry: (_, _) => null,
          overrides: [
            almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
            puertoDeObligacionesProvider.overrideWithValue(puerto),
            misGruposProvider.overrideWith(
              (ref) async => [
                for (var i = 1; i <= 6; i++) GrupoMio.desdeJson(part('p$i')),
              ],
            ),
          ],
        );
        addTearDown(c.dispose);
        addTearDown(c.listen(misCuotasAbiertasProvider, (_, _) {}).close);
        final cuotas = await c.read(misCuotasAbiertasProvider.future);
        expect(puerto.maximoALaVez, lecturasALaVez);
        // Mismo vencimiento en todas: el orden no depende de quién contestó primero.
        expect(cuotas.map((o) => o.obligacionId), [
          for (final i in [1, 2, 4, 5, 6]) 'p$i',
        ]);
        // Refrescar los grupos sin cambios no vuelve a pedir las cuotas.
        final pedidas = puerto.pedidas;
        c.invalidate(misGruposProvider);
        await c.read(misGruposProvider.future);
        await c.read(misCuotasAbiertasProvider.future);
        expect(puerto.pedidas, pedidas);
      },
    );

    testWidgets(
      'inválido: «Volver a intentar» de la tarjeta vuelve a leer de verdad',
      (tester) async {
        final puerto = _PuertoLento(falla: {'p1'});
        await tester.pumpWidget(
          ProviderScope(
            retry: (_, _) => null,
            overrides: [
              almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
              puertoDeObligacionesProvider.overrideWithValue(puerto),
              misGruposProvider.overrideWith(
                (ref) async => [GrupoMio.desdeJson(part('p1'))],
              ),
            ],
            child: MaterialApp(
              theme: temaDesde(Tokens.claro, Brightness.light),
              home: const Scaffold(body: TarjetaDeProximoAporte()),
            ),
          ),
        );
        await tester.pump(const Duration(milliseconds: 50));
        await tester.pumpAndSettle();
        expect(find.byKey(const ValueKey('inicio-aportar')), findsNothing);
        puerto.falla.clear();
        await tester.tap(find.text('Volver a intentar'));
        await tester.pump(const Duration(milliseconds: 50));
        await tester.pumpAndSettle();
        expect(find.byKey(const ValueKey('inicio-aportar')), findsOneWidget);
      },
    );
  });
}

/// Un puerto que tarda y cuenta cuántas lecturas tuvo a la vez. DOBLE declarado.
class _PuertoLento implements PuertoDeObligaciones {
  _PuertoLento({required this.falla});
  final Set<String> falla;
  int pedidas = 0;
  int maximoALaVez = 0;
  int _ahora = 0;

  @override
  Future<List<ObligacionAbierta>> abiertas(String participanteId) async {
    pedidas++;
    _ahora++;
    if (_ahora > maximoALaVez) maximoALaVez = _ahora;
    // Los primeros tardan más: llegan al revés de como se pidieron.
    await Future<void>.delayed(
      Duration(milliseconds: 20 - int.parse(participanteId.substring(1))),
    );
    _ahora--;
    if (falla.contains(participanteId)) throw const CuotaIlegible();
    return [obligacionDesdeJson(_cuota(id: participanteId))];
  }

  @override
  Future<ObligacionAbierta> obligacion(String obligacionId) =>
      throw UnimplementedError();
}
