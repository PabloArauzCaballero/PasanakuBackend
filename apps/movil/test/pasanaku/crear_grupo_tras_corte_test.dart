import 'dart:async';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/mis_grupos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/cu20_crear_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_crear_grupo.dart';
import 'package:aportaya_movil/proveedores/idempotencia.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_crear_grupo.dart';

/// Qué se lee, qué clave viaja y qué se vuelve a pedir cuando el alta del grupo falla.
///
/// Backend simulado: cada respuesta de `POST /grupos` sale en orden (`grupos.yaml`); `null` es un corte de red.
/// Devuelve las claves con que salió cada envío.
/// Con [espera], ninguna respuesta llega hasta que se completa.
List<String?> _servidor(
  Dio dio,
  List<Map<String, dynamic>?> respuestas, {
  Future<void>? espera,
}) {
  final claves = <String?>[];
  dio.interceptors.add(
    InterceptorsWrapper(
      onRequest: (o, h) async {
        if (o.method != 'POST' || o.path != '/grupos') return h.next(o);
        claves.add(o.headers['Idempotency-Key'] as String?);
        final cuerpo = respuestas.removeAt(0);
        if (espera != null) await espera;
        if (cuerpo == _creado) {
          return h.resolve(
            Response(requestOptions: o, statusCode: 201, data: cuerpo),
          );
        }
        h.reject(
          cuerpo == null
              ? DioException.connectionError(requestOptions: o, reason: 'corte')
              : DioException.badResponse(
                  statusCode: cuerpo['estado'] as int? ?? 422,
                  requestOptions: o,
                  response: Response<dynamic>(
                    requestOptions: o,
                    statusCode: cuerpo['estado'] as int? ?? 422,
                    data: cuerpo,
                  ),
                ),
          // Que pase por los interceptores de la app, como un error de verdad.
          true,
        );
      },
    ),
  );
  return claves;
}

const _yaUsada = {
  'codigo': 'AP-CU20-02',
  'mensaje': 'x',
  'trazaId': 'traza-02',
};
const _creado = {
  'grupoId': '11111111-1111-4111-8111-111111111111',
  'fondoPorPeriodo': '1000.00',
};
const _sinTarifa = {'codigo': 'AP-CU20-01', 'mensaje': 'x', 'trazaId': 't'};

Future<List<String?>> _montar(
  WidgetTester tester,
  List<Map<String, dynamic>?> respuestas, {
  Widget pantalla = const PantallaCrearGrupo(),
  List<Override> extra = const [],
  Future<void>? espera,
}) async {
  tester.view.physicalSize = const Size(1080, 7000);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final (:dio, adaptador: _) = dioSimulado();
  final claves = _servidor(dio, respuestas, espera: espera);
  await tester.pumpWidget(conApp(pantalla, dio: dio, extra: extra));
  await asentar(tester);
  if (pantalla is _Antes) await _entrar(tester);
  await _llenarYCrear(tester, enCurso: espera != null);
  return claves;
}

/// La pantalla de la que se entra a «Crear grupo» y a la que se vuelve. Mira la lista, como la pestaña «Grupos».
class _Antes extends ConsumerWidget {
  const _Antes();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    ref.watch(misGruposProvider);
    return Center(
      child: TextButton(
        onPressed: () => Navigator.of(context).push(
          MaterialPageRoute<void>(builder: (_) => const PantallaCrearGrupo()),
        ),
        child: const Text('entrar'),
      ),
    );
  }
}

Future<void> _entrar(WidgetTester tester) async {
  await tester.tap(find.text('entrar'));
  await tester.pumpAndSettle();
}

Future<void> _salir(WidgetTester tester) async {
  tester.state<NavigatorState>(find.byType(Navigator)).pop();
  await tester.pumpAndSettle();
  expect(find.byType(PantallaCrearGrupo), findsNothing);
}

Future<void> _llenarYCrear(WidgetTester tester, {bool enCurso = false}) async {
  await _escribir(tester, 0, 'Grupo de prueba');
  await _escribir(tester, 1, '200,00');
  await siguientePaso(tester, veces: 2);
  await _crear(tester, enCurso: enCurso);
}

Future<void> _escribir(WidgetTester tester, int campo, String texto) async {
  await tester.enterText(find.byType(EditableText).at(campo), texto);
  await tester.pump();
}

/// Con [enCurso] no espera a que se quede quieta: el botón gira hasta que llega la respuesta.
Future<void> _crear(WidgetTester tester, {bool enCurso = false}) async {
  await tester.tap(find.widgetWithText(Boton, 'Crear grupo'));
  if (enCurso) return tester.pump(const Duration(milliseconds: 250));
  await asentar(tester);
}

void main() {
  testWidgets(
    'corte de red y un dato cambiado: no crea otro y dice que el grupo puede estar creado',
    (tester) async {
      final claves = await _montar(tester, [null, _yaUsada]);
      await pasoAnterior(tester);
      await pasoAnterior(tester);
      await _escribir(tester, 0, 'Otro nombre');
      await siguientePaso(tester, veces: 2);
      await _crear(tester);

      expect(claves, hasLength(2));
      expect(claves.first, isNotNull);
      expect(claves.last, claves.first, reason: 'la misma clave');
      expect(
        find.text(
          'Puede que el grupo ya se haya creado. Miralo en Grupos antes de crear otro.',
        ),
        findsOneWidget,
      );
      expect(find.textContaining('habilitada'), findsNothing);
      expect(find.textContaining('traza-02'), findsOneWidget);
    },
  );

  testWidgets(
    'un rechazo que no llega a marcar ningún campo se explica igual',
    (tester) async {
      await _montar(tester, [
        {
          'codigo': 'AP-CU20-07',
          'mensaje': 'x',
          'detalle': {'cuposMax': 200, 'aporteMax': '9000.00', 'moneda': 'BOB'},
          'trazaId': 'traza-07',
        },
      ]);
      expect(find.textContaining('Revisá lo marcado'), findsNothing);
      expect(
        find.textContaining('Tu etapa todavía no permite un grupo de este'),
        findsOneWidget,
      );
    },
  );

  testWidgets(
    'AP-CU20-02: adentro la clave es la misma aunque se insista; al salir y volver a entrar es otra',
    (tester) async {
      final claves = await _montar(tester, [
        null,
        _yaUsada,
        _yaUsada,
        null,
      ], pantalla: const _Antes());
      await _crear(tester);
      await _crear(tester);
      expect(claves, hasLength(3));
      expect(claves.toSet(), hasLength(1), reason: 'adentro no cambia');

      await _salir(tester);
      await _entrar(tester);
      await _llenarYCrear(tester);
      expect(claves, hasLength(4));
      expect(claves.last, isNotNull);
      expect(claves.last, isNot(claves.first));
    },
  );

  testWidgets(
    'AP-CU20-02 y después un corte: la clave ya estaba usada y al salir se suelta',
    (tester) async {
      final claves = await _montar(tester, [
        _yaUsada,
        null,
        null,
      ], pantalla: const _Antes());
      await _crear(tester);
      await _salir(tester);
      await _entrar(tester);
      await _llenarYCrear(tester);
      expect(claves[1], claves[0]);
      expect(claves[2], isNot(claves[0]));
    },
  );

  testWidgets(
    'corte sin respuesta: al salir y volver a entrar la clave sigue',
    (tester) async {
      final claves = await _montar(tester, [
        null,
        null,
      ], pantalla: const _Antes());
      await _salir(tester);
      await _entrar(tester);
      await _llenarYCrear(tester);
      expect(claves, hasLength(2));
      expect(claves.last, claves.first);
    },
  );

  testWidgets(
    'salir mientras se crea el grupo no da error cuando llega la respuesta',
    (tester) async {
      final respuesta = Completer<void>();
      final claves = await _montar(
        tester,
        [_yaUsada],
        pantalla: const _Antes(),
        espera: respuesta.future,
      );
      expect(claves, hasLength(1), reason: 'el pedido ya salió');
      tester.state<NavigatorState>(find.byType(Navigator)).pop();
      await asentar(tester);
      expect(find.byType(PantallaCrearGrupo), findsNothing);

      respuesta.complete();
      await asentar(tester);
      expect(tester.takeException(), isNull);
      expect(find.text('entrar'), findsOneWidget);
    },
  );

  testWidgets(
    'el grupo se creó con la persona ya afuera: cierra ese intento, no el de un pago, y la lista se vuelve a pedir',
    (tester) async {
      final respuesta = Completer<void>();
      var pedidos = 0;
      await _montar(
        tester,
        [_creado],
        pantalla: const _Antes(),
        espera: respuesta.future,
        extra: [
          misGruposProvider.overrideWith((ref) async {
            pedidos += 1;
            return const <GrupoMio>[];
          }),
        ],
      );
      final contenedor = ProviderScope.containerOf(
        tester.element(find.byType(PantallaCrearGrupo)),
      );
      final pago = contenedor
          .read(idempotenciaProvider.notifier)
          .claveDe('cu21-pagar-con-saldo-1');
      tester.state<NavigatorState>(find.byType(Navigator)).pop();
      await asentar(tester);
      expect(
        contenedor.read(idempotenciaProvider),
        contains(CrearGrupo.formularioId),
        reason: 'todavía no se sabe si se creó',
      );
      expect(pedidos, 1);

      respuesta.complete();
      await asentar(tester);
      expect(tester.takeException(), isNull);
      final claves = contenedor.read(idempotenciaProvider);
      expect(claves.keys, ['cu21-pagar-con-saldo-1']);
      expect(claves.values.single.clave, pago);
      expect(pedidos, 2);
    },
  );

  for (final (caso, respuesta, pedidos) in [
    ('AP-CU20-02', _yaUsada, 2),
    ('un corte sin respuesta', null, 2),
    ('un 503', {'estado': 503, 'codigo': 'AP-SYS-01', 'mensaje': 'x'}, 2),
    ('un rechazo que no creó nada', _sinTarifa, 1),
  ]) {
    testWidgets(
      'la lista de grupos tras $caso: ${pedidos > 1 ? 'se vuelve a pedir' : 'no se vuelve a pedir'}',
      (tester) async {
        var veces = 0;
        await _montar(
          tester,
          [respuesta],
          pantalla: const _Antes(),
          extra: [
            misGruposProvider.overrideWith((ref) async {
              veces += 1;
              return const <GrupoMio>[];
            }),
          ],
        );
        await _salir(tester);
        expect(veces, pedidos);
      },
    );
  }
}
