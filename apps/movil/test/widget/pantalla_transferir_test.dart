import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';
import '../rendimiento/red_simulada.dart' show sesionConUsuario;
import 'package:aportaya_movil/dominio/cu10_seguimiento_de_recarga.dart'
    show ahoraProvider;
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_transferir.dart';

const _ana = 'b8000000-0000-4000-8000-0000000000a1';
const cuenta = '11111111-1111-4111-8111-111111111111';
const _destino = '7d7d7d7d-1111-4111-8111-7d7d7d7d7d7d';
const ruta = '/billetera/transferencias';

/// H6.S1.M4 · Transferir: el contacto lleva avatar, el resumen se confirma en una hoja y
/// cerrar la hoja no envía nada. Correcto, límite (cancelar) e inválido (sin datos).
void main() {
  late List<RequestOptions> enviados;
  late List<RequestOptions> desafios;
  Future<(Dio, List<String?>)> montar(
    WidgetTester tester, {
    int cortes = 0,
    String? destinoRechazado,
    int estadoDelRechazo = 422,
    AlmacenEnMemoria? telefono,
    bool yaSalioUnaIgual = false,
    Duration adelanto = Duration.zero,
  }) async {
    var porCortar = cortes;
    enviados = [];
    desafios = [];
    // Un teléfono alto: el teclado propio y el botón fijo caben sin taparse.
    tester.view.physicalSize = const Size(412, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    final claves = <String?>[];
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.path == '/sesiones/desafios') desafios.add(o);
          if (o.method == 'POST' && o.path == ruta) {
            claves.add(o.headers['Idempotency-Key'] as String?);
            enviados.add(o);
            if (porCortar-- > 0) {
              return h.reject(
                DioException.connectionError(
                  requestOptions: o,
                  reason: 'corte',
                ),
                true,
              );
            }
          }
          h.next(o);
        },
      ),
    );
    conSegundoFactor(adaptador);
    if (yaSalioUnaIgual) {
      Map<String, dynamic> bs(String m) => {'monto': m, 'moneda': 'BOB'};
      adaptador.onGet(
        '/billetera/$cuenta/movimientos',
        (s) => s.reply(200, {
          'cuentaId': cuenta,
          'movimientos': [
            {
              'id': _destino,
              'sentido': 'DEBITO',
              'monto': bs('25.50'),
              'saldoDisponiblePosterior': bs('100.00'),
              'saldoRetenidoPosterior': bs('0.00'),
              'glosa': 'Almuerzo',
              'registradoEn': DateTime.now()
                  .subtract(const Duration(minutes: 2, seconds: 5))
                  .toUtc()
                  .toIso8601String(),
            },
          ],
        }),
      );
    }
    adaptador.onPost(
      '$ruta/destino',
      (s) => destinoRechazado == null
          ? s.reply(200, {
              'destinoDeConfirmacion': _destino,
              'destinatario': '****4321',
            })
          : s.reply(estadoDelRechazo, {
              'codigo': destinoRechazado,
              'mensaje': 'texto crudo del servidor',
              'trazaId': 't',
            }),
    );
    adaptador.onPost(
      ruta,
      (s) => s.reply(
        201,
        ejemplo('nucleo-financiero', 'transferirSaldo', 'ok')['cuerpo'],
      ),
    );
    await tester.pumpWidget(
      conApp(
        const PantallaTransferir(cuentaOrigenId: cuenta),
        dio: dio,
        almacen: telefono,
        extra: [
          if (telefono != null)
            sesionProvider.overrideWithValue(await sesionConUsuario(_ana)),
          ahoraProvider.overrideWithValue(() => DateTime.now().add(adelanto)),
        ],
      ),
    );
    await tester.pump();
    return (dio, claves);
  }

  Future<void> llenar(WidgetTester tester) async {
    await teclearMonto(tester, '25,50');
    await tester.enterText(find.byType(TextField).at(1), 'maria.lopez');
    await tester.enterText(find.byType(TextField).at(2), 'Almuerzo');
    await tester.pump();
  }

  testWidgets(
    'correcto: el contacto muestra avatar y la hoja resume antes de enviar',
    (tester) async {
      final (_, claves) = await montar(tester);
      expect(find.text('Todavía no elegiste a quién'), findsOneWidget);
      await llenar(tester);
      expect(find.text('maria.lopez'), findsWidgets);
      expect(find.text('M'), findsOneWidget);
      await tester.tap(find.widgetWithText(FilledButton, 'Transferir'));
      await tester.pumpAndSettle();
      expect(find.text('Revisá antes de transferir'), findsOneWidget);
      expect(find.text('Almuerzo'), findsWidgets);
      expect(claves, isEmpty, reason: 'la hoja se muestra antes de enviar');
      expect(find.textContaining('****4321'), findsOneWidget);
      await tester.tap(find.text('Confirmar transferencia'));
      await asentar(tester);
      expect(claves, isEmpty, reason: 'sin el código no se transfiere');
      expect(find.text('Para maria.lopez · ****4321'), findsOneWidget);
      await escribirCodigo(tester);
      expect(claves, hasLength(1));
      expect(desafios.single.data, {
        'proposito': 'TRANSFERENCIA',
        'ligadura': {
          'cuentaBilleteraId': cuenta,
          'instrumentoDestinoId': _destino,
          'monto': '25.50',
          'moneda': 'BOB',
          'claveIdempotencia': claves.single,
        },
      });
      expect((enviados.single.data as Map)['evidenciaMfa'], evidenciaDePrueba);
      expect(claves.single, isNotEmpty);
      expect(find.text('Transferencia hecha'), findsOneWidget);
    },
  );

  testWidgets('límite: cancelar la hoja no envía nada y conserva lo escrito', (
    tester,
  ) async {
    final (_, claves) = await montar(tester);
    await llenar(tester);
    await tester.tap(find.widgetWithText(FilledButton, 'Transferir'));
    await tester.pumpAndSettle();
    await tester.tapAt(const Offset(10, 10));
    await tester.pumpAndSettle();
    expect(find.text('Revisá antes de transferir'), findsNothing);
    expect(claves, isEmpty);
    expect(find.text('25,5'), findsNothing);
    expect(find.text('maria.lopez'), findsWidgets);
  });

  testWidgets('inválido: sin destino el botón no abre la hoja', (tester) async {
    await montar(tester);
    await teclearMonto(tester, '10');
    await tester.pump();
    final boton = tester.widget<FilledButton>(
      find.widgetWithText(FilledButton, 'Transferir'),
    );
    expect(boton.onPressed, isNull);
    expect(find.text('Revisá antes de transferir'), findsNothing);
  });

  Future<void> hastaElCodigo(WidgetTester tester) async {
    await llenar(tester);
    await tester.tap(find.widgetWithText(FilledButton, 'Transferir'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Confirmar transferencia'));
    await asentar(tester);
  }

  testWidgets('límite: volver desde el código no transfiere', (tester) async {
    final (_, claves) = await montar(tester);
    await hastaElCodigo(tester);
    await tester.tap(find.text('Volver sin transferir'));
    await asentar(tester);
    expect(claves, isEmpty);
    expect(find.text('maria.lopez'), findsWidgets);
  });

  testWidgets(
    'límite: ya salió una igual hace 2 minutos → lo dice antes del resumen; cancelar no envía',
    (tester) async {
      final (_, claves) = await montar(tester, yaSalioUnaIgual: true);
      await llenar(tester);
      await tester.tap(find.widgetWithText(FilledButton, 'Transferir'));
      await asentar(tester);
      expect(find.text('¿Es otro pago?'), findsOneWidget);
      expect(find.textContaining('hace 2 minutos'), findsOneWidget);
      await tester.tap(find.text('Cancelar'));
      await asentar(tester);
      expect(find.text('Revisá antes de transferir'), findsNothing);
      expect(desafios, isEmpty);
      expect(claves, isEmpty);
      await tester.tap(find.widgetWithText(FilledButton, 'Transferir'));
      await asentar(tester);
      await tester.tap(find.text('Sí, es otro pago'));
      await asentar(tester);
      expect(find.text('Revisá antes de transferir'), findsOneWidget);
    },
  );

  testWidgets(
    'inválido: el servidor NO exige el código y la app se cierra escribiéndolo → al volver no transfiere',
    (tester) async {
      // El doble acepta la transferencia sin evidencia (TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR=false).
      final telefono = AlmacenEnMemoria();
      await montar(tester, telefono: telefono);
      await hastaElCodigo(tester);
      final anotada = await telefono.leer('operacion_en_duda_$_ana');
      expect(anotada, contains('"mandada":false'));
      await tester.pumpWidget(const SizedBox());
      await tester.pump();
      // De golpe: lo anotado sigue en el teléfono.
      await telefono.guardar('operacion_en_duda_$_ana', anotada!);

      await montar(
        tester,
        telefono: telefono,
        adelanto: const Duration(minutes: 2),
      );
      await asentar(tester);
      expect(enviados, isEmpty);
      expect(
        find.text('Tu operación anterior quedó sin confirmar'),
        findsOneWidget,
      );
      expect(find.textContaining('25,50'), findsOneWidget);
      expect(find.text('Transferencia hecha'), findsNothing);
      await tester.tap(find.text('Seguir'));
      await asentar(tester);
      await hastaElCodigo(tester);
      expect(
        enviados,
        isEmpty,
        reason: 'se confirma de nuevo, con otro código',
      );
      await escribirCodigo(tester);
      expect(enviados, hasLength(1));
      expect((enviados.single.data as Map)['evidenciaMfa'], evidenciaDePrueba);
    },
  );

  testWidgets(
    'límite: al pedir el código ya queda anotada; volver la borra y un corte la deja mandada',
    (tester) async {
      final telefono = AlmacenEnMemoria();
      Future<String?> anotada() => telefono.leer('operacion_en_duda_$_ana');
      await montar(tester, cortes: 1, telefono: telefono);
      await hastaElCodigo(tester);
      expect(await anotada(), contains('"mandada":false'));
      expect(enviados, isEmpty);
      await tester.tap(find.text('Volver sin transferir'));
      await asentar(tester);
      expect(await anotada(), isNull);
      await tester.tap(find.widgetWithText(FilledButton, 'Transferir'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Confirmar transferencia'));
      await asentar(tester);
      await escribirCodigo(tester);
      expect(await anotada(), contains('"mandada":true'));
      expect(await anotada(), isNot(contains(evidenciaDePrueba)));
      await tester.tap(find.text('Comprobar la transferencia'));
      await asentar(tester);
      expect(await anotada(), isNull);
    },
  );

  testWidgets(
    'inválido: el alias no existe → lo dice antes de pedir nada, sin el texto crudo',
    (tester) async {
      final (_, claves) = await montar(tester, destinoRechazado: 'AP-CU12-02');
      await llenar(tester);
      await tester.tap(find.widgetWithText(FilledButton, 'Transferir'));
      await asentar(tester);
      expect(find.text('Revisá antes de transferir'), findsNothing);
      expect(find.textContaining('texto crudo'), findsNothing);
      expect(desafios, isEmpty);
      expect(claves, isEmpty);
    },
  );

  // Cada rechazo dice lo suyo: «no pudimos comprobar» no es «no existe» (e1 H4.S2.M18).
  for (final (codigo, estado, texto) in [
    ('AP-CU12-02', 422, 'No encontramos a esa persona en tus grupos.'),
    ('AP-CU12-19', 503, 'No pudimos comprobar a quién le va a llegar.'),
    ('AP-CU12-20', 422, 'Hay más de una persona con ese nombre'),
    ('AP-CU12-21', 422, 'Ese nombre es el tuyo.'),
    ('AP-CU12-24', 422, 'A un grupo no se le transfiere'),
    ('AP-VAL-01', 400, 'Hay algo escrito que no se puede mandar.'),
  ]) {
    testWidgets('inválido: $codigo tiene su mensaje y no llega al código', (
      tester,
    ) async {
      final (_, claves) = await montar(
        tester,
        destinoRechazado: codigo,
        estadoDelRechazo: estado,
      );
      await llenar(tester);
      await tester.tap(find.widgetWithText(FilledButton, 'Transferir'));
      await asentar(tester);
      expect(find.textContaining(texto), findsOneWidget);
      expect(find.textContaining('QR'), findsNothing);
      expect(desafios, isEmpty);
      expect(claves, isEmpty);
    });
  }

  testWidgets('límite: con importe cero no se puede y se dice por qué', (
    tester,
  ) async {
    await montar(tester);
    await teclearMonto(tester, '0,00');
    await tester.enterText(find.byType(TextField).at(1), 'maria.lopez');
    await tester.enterText(find.byType(TextField).at(2), 'Almuerzo');
    await tester.pump();
    expect(
      find.text('El importe tiene que ser mayor que cero.'),
      findsOneWidget,
    );
  });

  testWidgets(
    'inválido: se corta al enviar → en duda; comprobar repite la MISMA, sin otro código',
    (tester) async {
      final (_, claves) = await montar(tester, cortes: 1);
      await hastaElCodigo(tester);
      await escribirCodigo(tester);
      expect(find.text('No sabemos si la transferencia salió'), findsOneWidget);
      expect(find.text('Transferencia hecha'), findsNothing);
      await tester.tap(find.text('Comprobar la transferencia'));
      await asentar(tester);
      expect(claves, hasLength(2));
      expect(claves[1], claves[0]);
      expect(enviados[1].data, enviados[0].data);
      expect(desafios, hasLength(1));
      expect(find.text('Transferencia hecha'), findsOneWidget);
    },
  );
}
