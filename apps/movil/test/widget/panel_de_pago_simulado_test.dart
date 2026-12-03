import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/pantallas/pasanaku/panel_de_pago_simulado.dart';
import 'package:aportaya_movil/pantallas/pasanaku/textos_de_pago_simulado.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _pago = '5f0c1a6e-2b0e-4c1d-9a51-7d7a2b9e0c01';
const _ruta = '/qr/simulador/pagos/$_pago';

/// EJEC-18 · «Simular pago recibido». El servidor está doblado (DOBLE declarado,
/// regla 65: `dioSimulado`); los datos son SINTÉTICOS. Lo que se prueba es que la app
/// solo muestra el botón cuando el servidor expone la pasarela simulada, que manda el
/// aviso sin cuerpo (monto y moneda los pone el servidor) y que pinta lo releído.
/// Los pedidos que de verdad salieron («MÉTODO ruta», en orden) y sus cuerpos. El
/// callback de `onGet` del adaptador corre al registrarse, no por pedido: no sirve para contar.
({List<String> pedidos, List<Object?> cuerpos}) registrarPedidos(Dio dio) {
  final pedidos = <String>[];
  final cuerpos = <Object?>[];
  dio.interceptors.add(
    InterceptorsWrapper(
      onRequest: (o, h) {
        pedidos.add('${o.method} ${o.path}');
        cuerpos.add(o.data);
        h.next(o);
      },
    ),
  );
  return (pedidos: pedidos, cuerpos: cuerpos);
}

void main() {
  Map<String, Object?> pago(String estado) => {
    'pagoId': _pago,
    'obligacionId': '5f0c1a6e-2b0e-4c1d-9a51-7d7a2b9e0c02',
    'periodoId': '5f0c1a6e-2b0e-4c1d-9a51-7d7a2b9e0c03',
    'monto': {'monto': '250.00', 'moneda': 'BOB'},
    'estadoAviso': estado,
  };

  Future<void> abrir(
    WidgetTester tester,
    dio, {
    bool pagosDePrueba = true,
  }) async {
    tester.view.physicalSize = const Size(1080, 2280);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      conApp(
        const Scaffold(body: PanelDePagoSimulado(pagoId: _pago)),
        dio: dio,
        pagosDePrueba: pagosDePrueba,
      ),
    );
    await asentar(tester);
  }

  testWidgets('correcto: rótulo + botón; avisa sin cuerpo y muestra lo releído', (
    tester,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    final (:pedidos, :cuerpos) = registrarPedidos(dio);
    adaptador.onGet(_ruta, (s) => s.reply(200, pago('SIN_AVISO')));
    adaptador.onPost(
      '$_ruta/aviso',
      (s) => s.reply(200, {
        'estado': 'PROCESADO',
        'webhookId': '5f0c1a6e-2b0e-4c1d-9a51-7d7a2b9e0c04',
        'pagoId': _pago,
      }),
    );
    await abrir(tester, dio);
    expect(find.text(TextosDePagoSimulado.rotulo), findsOneWidget);
    expect(
      find.textContaining(TextosDePagoSimulado.esperandoAviso),
      findsOneWidget,
    );
    // Lo que dirá el servidor al releer: «confirmado» solo puede salir de esta lectura.
    adaptador.onGet(_ruta, (s) => s.reply(200, pago('PROCESADO')));
    await tester.tap(find.widgetWithText(Boton, TextosDePagoSimulado.boton));
    await asentar(tester);
    expect(pedidos, [
      'GET $_ruta',
      'POST $_ruta/aviso',
      'GET $_ruta',
    ], reason: 'avisa y después relee el servidor');
    expect(
      cuerpos[1],
      isNull,
      reason: 'sin cuerpo: monto y moneda los pone el servidor',
    );
    expect(find.text(TextosDePagoSimulado.confirmado), findsOneWidget);
    expect(
      find.widgetWithText(Boton, TextosDePagoSimulado.boton),
      findsNothing,
    );
    expect(find.text(TextosDePagoSimulado.rotulo), findsOneWidget);
  });

  testWidgets(
    'límite: 404 (producción, pago ajeno o sin orden simulada) ⇒ nada',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(_ruta, (s) => s.reply(404, null));
      await abrir(tester, dio);
      expect(find.text(TextosDePagoSimulado.rotulo), findsNothing);
      expect(find.byType(Boton), findsNothing);
    },
  );

  testWidgets(
    'límite: sin la bandera de build ni se pregunta (solo puede apagar)',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      final (:pedidos, cuerpos: _) = registrarPedidos(dio);
      adaptador.onGet(_ruta, (s) => s.reply(200, pago('SIN_AVISO')));
      await abrir(tester, dio, pagosDePrueba: false);
      expect(pedidos, isEmpty);
      expect(find.text(TextosDePagoSimulado.rotulo), findsNothing);
    },
  );

  testWidgets('inválido: aviso rechazado ⇒ mensaje propio y el botón sigue', (
    tester,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet(_ruta, (s) => s.reply(200, pago('SIN_AVISO')));
    adaptador.onPost(
      '$_ruta/aviso',
      (s) => s.reply(422, {
        'codigo': 'AP-CU100-12',
        'mensaje': 'texto crudo del servidor',
        'detalle': {},
        'trazaId': 't',
      }),
    );
    await abrir(tester, dio);
    await tester.tap(find.widgetWithText(Boton, TextosDePagoSimulado.boton));
    await asentar(tester);
    expect(find.text(TextosDePagoSimulado.noSePudoSimular), findsOneWidget);
    expect(find.textContaining('texto crudo'), findsNothing);
    expect(
      find.widgetWithText(Boton, TextosDePagoSimulado.boton),
      findsOneWidget,
    );
  });

  testWidgets('inválido: no se pudo leer ⇒ error accionable que relee', (
    tester,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet(_ruta, (s) => s.reply(500, {'codigo': 'AP-GW-500'}));
    await abrir(tester, dio);
    expect(find.text(TextosDePagoSimulado.noSePudoLeer), findsOneWidget);
    adaptador.onGet(_ruta, (s) => s.reply(200, pago('DESCARTADO')));
    await tester.tap(
      find.widgetWithText(Boton, TextosDePagoSimulado.reintentar),
    );
    await asentar(tester);
    expect(find.text(TextosDePagoSimulado.descartado), findsOneWidget);
  });
}
