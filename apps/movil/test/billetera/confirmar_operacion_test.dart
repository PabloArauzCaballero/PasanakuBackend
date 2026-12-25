import 'package:aportaya_movil/pantallas/billetera/confirmar_operacion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';

/// H7.S1.M1 · la confirmación común, contra un DOBLE declarado de `identidad` 2.7.0 (regla 65).
/// Se prueba con el caso de la compra, que es quien la usa desde otra carpeta. Datos SINTÉTICOS.
const _operacion = OperacionAConfirmar(
  proposito: PropositoDeConfirmacion.compra,
  cuentaBilleteraId: '334cc0fa-e284-49fa-82e3-7570015d12af',
  instrumentoDestinoId: '7d7d7d7d-1111-4111-8111-7d7d7d7d7d7d',
  monto: '45.00',
  moneda: 'BOB',
  claveIdempotencia: '99999999-9999-4999-8999-999999999999',
);

void main() {
  late List<RequestOptions> pedidos;
  late List<String?> resultados;

  Future<void> abrir(
    WidgetTester t, {
    List<String> rechazos = const [],
    String? alAbrir,
    Map<String, Object?>? detalle,
  }) async {
    t.view.physicalSize = const Size(412, 915);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    pedidos = [];
    resultados = [];
    final (:dio, :adaptador) = dioSimulado();
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          pedidos.add(o);
          h.next(o);
        },
      ),
    );
    conSegundoFactor(adaptador, rechazos: rechazos);
    if (alAbrir != null) {
      adaptador.onPost(
        '/sesiones/desafios',
        (s) => s.reply(422, {
          'codigo': alAbrir,
          'detalle': ?detalle,
          'mensaje': 'texto crudo del servidor',
          'trazaId': 't',
        }),
      );
    }
    await t.pumpWidget(
      conApp(
        Builder(
          builder: (context) => Scaffold(
            body: TextButton(
              onPressed: () async => resultados.add(
                await confirmarOperacion(
                  context,
                  operacion: _operacion,
                  destinatario: 'Pollos Doña Rosa',
                  textos: TextosDeLoQueSeConfirma.compra,
                ),
              ),
              child: const Text('comprar'),
            ),
          ),
        ),
        dio: dio,
        movimientoReducido: true,
      ),
    );
    await t.tap(find.text('comprar'));
    await asentar(t);
  }

  testWidgets(
    'correcto: muestra a quién y cuánto, liga el código a la operación y devuelve la evidencia',
    (t) async {
      await abrir(t);
      expect(find.text('Para Pollos Doña Rosa'), findsOneWidget);
      expect(find.textContaining(RegExp(r'^Bs\s45,00$')), findsOneWidget);
      expect(find.text('Confirmá esta compra'), findsOneWidget);
      expect(pedidos.single.data, {
        'proposito': 'COMPRA',
        'ligadura': {
          'cuentaBilleteraId': _operacion.cuentaBilleteraId,
          'instrumentoDestinoId': _operacion.instrumentoDestinoId,
          'monto': '45.00',
          'moneda': 'BOB',
          'claveIdempotencia': _operacion.claveIdempotencia,
        },
      });
      expect(resultados, isEmpty);
      await escribirCodigo(t);
      expect(resultados, [evidenciaDePrueba]);
      expect(find.text('Confirmá esta compra'), findsNothing);
    },
  );

  testWidgets('límite: volver sin comprar devuelve null', (t) async {
    await abrir(t);
    await t.tap(find.text('Volver sin comprar'));
    await asentar(t);
    expect(resultados, [null]);
  });

  testWidgets('límite: tocar afuera también devuelve null', (t) async {
    await abrir(t);
    await t.tapAt(const Offset(200, 20));
    await asentar(t);
    expect(resultados, [null]);
  });

  testWidgets(
    'inválido: código incorrecto no cierra la hoja; se pide otro para la MISMA operación',
    (t) async {
      await abrir(t, rechazos: ['AP-CU04-04']);
      await escribirCodigo(t);
      expect(resultados, isEmpty);
      expect(find.text('Ese código no es el correcto'), findsOneWidget);
      await t.tap(find.text('Pedir otro código'));
      await asentar(t);
      final desafios = [
        for (final p in pedidos)
          if (p.path == '/sesiones/desafios') p,
      ];
      expect(desafios, hasLength(2));
      expect(
        desafios[1].headers['Idempotency-Key'],
        isNot(desafios[0].headers['Idempotency-Key']),
      );
      expect(desafios[1].data, desafios[0].data);
    },
  );

  for (final (codigo, titulo) in [
    ('AP-CU04-05', 'Demasiados intentos'),
    ('AP-CU04-08', 'Ese código ya no sirve'),
  ]) {
    testWidgets('inválido: $titulo → lo explica y no devuelve evidencia', (
      t,
    ) async {
      await abrir(t, rechazos: [codigo]);
      await escribirCodigo(t);
      expect(find.text(titulo), findsOneWidget);
      expect(find.textContaining('texto crudo'), findsNothing);
      expect(resultados, isEmpty);
    });
  }

  for (final (nombre, detalle, texto) in [
    (
      'correcto: con la fecha del servidor',
      {'habilitadoDesde': '2026-12-26T02:30:00Z'},
      'Vas a poder confirmar desde el 25 dic 2026, 22:30 (La Paz).',
    ),
    ('límite: sin fecha', null, 'Probá más tarde.'),
    (
      'inválido: con una fecha que no se entiende',
      {'habilitadoDesde': 'mañana'},
      'Probá más tarde.',
    ),
  ]) {
    testWidgets('factor recién cambiado · $nombre', (t) async {
      await abrir(t, alAbrir: 'AP-CU04-11', detalle: detalle);
      expect(
        find.text('Tu segundo factor se activó hace poco'),
        findsOneWidget,
      );
      expect(find.textContaining(texto), findsOneWidget);
      expect(find.text('Pedir otro código'), findsNothing);
      expect(resultados, isEmpty);
    });
  }

  testWidgets('inválido: sin segundo factor ofrece activarlo', (t) async {
    await abrir(t, alAbrir: 'AP-CU04-06');
    expect(find.text('Activar mi segundo factor'), findsOneWidget);
    expect(find.textContaining('texto crudo'), findsNothing);
    expect(resultados, isEmpty);
  });
}
