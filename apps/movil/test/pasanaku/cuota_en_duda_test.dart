import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/dominio/cu10_seguimiento_de_recarga.dart'
    show ahoraProvider;
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_aportar.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'doble_de_cuota.dart';

/// Pagar la cuota y quedarse sin respuesta, contra el doble declarado de `doble_de_cuota.dart`.

void main() {
  late DobleDeCuota doble;
  late DateTime ahora;

  setUp(() {
    doble = DobleDeCuota();
    ahora = DateTime.utc(2026, 12, 27, 12);
  });

  Finder boton(String texto) => find.widgetWithText(Boton, texto);
  final enDuda = find.text('No sabemos si tu pago salió');
  final hecho = find.text('Tu aporte quedó registrado');

  Future<void> tocar(WidgetTester t, String texto) async {
    await t.tap(boton(texto));
    await asentar(t);
  }

  /// Abre la cuota y manda el pago, que recibe ese `fallo`.
  Future<void> pagar(WidgetTester t, String fallo) async {
    doble.fallos = [fallo];
    t.view.physicalSize = const Size(412, 1600);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, adaptador: _) = dioSimulado();
    dio.interceptors.insert(0, InterceptorsWrapper(onRequest: doble.servidor));
    await t.pumpWidget(
      conApp(
        const PantallaAportar(obligacionId: cuota),
        dio: dio,
        movimientoReducido: true,
        pagosDePrueba: false,
        extra: [ahoraProvider.overrideWithValue(() => ahora)],
      ),
    );
    await asentar(t);
    await tocar(t, 'Aportar Bs 500,00');
  }

  Future<void> pagarSinRespuesta(WidgetTester t, String fallo) async {
    await pagar(t, fallo);
    expect(enDuda, findsOneWidget);
    expect(hecho, findsNothing);
    expect(boton('Aportar Bs 500,00'), findsNothing);
  }

  for (final fallo in ['se pierde', 'no llega']) {
    testWidgets(
      'enseguida, comprobar es el mismo pago ($fallo): la misma clave y un solo cobro',
      (t) async {
        await pagarSinRespuesta(t, fallo);
        await tocar(t, 'Comprobar el pago');
        expect(hecho, findsOneWidget);
        expect(doble.pagos, hasLength(2));
        expect(doble.pagos.toSet(), hasLength(1));
        expect(doble.cobradas, hasLength(1));
        expect(doble.preguntas, isEmpty);
      },
    );
  }

  testWidgets(
    'pasado un minuto pregunta por esa clave: si salió, muestra el aporte sin cobrar otra vez',
    (t) async {
      await pagarSinRespuesta(t, 'se pierde');
      ahora = ahora.add(const Duration(seconds: 61));
      await tocar(t, 'Comprobar el pago');
      expect(doble.preguntas, [doble.pagos.first]);
      expect(hecho, findsOneWidget);
      expect(doble.cobradas, hasLength(1));
    },
  );

  testWidgets(
    'pasado un minuto y sin haber salido: lo dice, y pagar de nuevo es otro pago',
    (t) async {
      await pagarSinRespuesta(t, 'no llega');
      ahora = ahora.add(const Duration(seconds: 61));
      await tocar(t, 'Comprobar el pago');
      expect(find.text('Tu pago no salió'), findsOneWidget);
      expect(doble.pagos, hasLength(1));
      expect(doble.cobradas, isEmpty);

      await tocar(t, 'Aportar Bs 500,00');
      expect(hecho, findsOneWidget);
      expect(doble.pagos.last, isNot(doble.pagos.first));
    },
  );

  testWidgets('un pago registrado que se rechazó tampoco salió', (t) async {
    await pagarSinRespuesta(t, 'se pierde');
    doble.estadoPago = 'RECHAZADO';
    ahora = ahora.add(const Duration(seconds: 61));
    await tocar(t, 'Comprobar el pago');
    expect(find.text('Tu pago no salió'), findsOneWidget);
    expect(doble.pagos, hasLength(1));
  });

  testWidgets(
    'si la pregunta no se puede contestar sigue en duda, con la misma clave',
    (t) async {
      await pagarSinRespuesta(t, 'se pierde');
      doble.procesando = true;
      ahora = ahora.add(const Duration(seconds: 61));
      await tocar(t, 'Comprobar el pago');
      expect(enDuda, findsOneWidget);
      doble.procesando = false;
      await tocar(t, 'Comprobar el pago');
      expect(hecho, findsOneWidget);
      expect(doble.preguntas.toSet(), {doble.pagos.first});
      expect(doble.cobradas, hasLength(1));
    },
  );

  testWidgets('en duda, un «no pude verificarlo» no la resuelve', (t) async {
    await pagarSinRespuesta(t, 'se pierde');
    doble.fallos = ['AP-CU21-07'];
    await tocar(t, 'Comprobar el pago');
    expect(enDuda, findsOneWidget);
  });

  // De entrada dicen que no se hizo: no se le pide a nadie que compruebe un pago que no salió.
  for (final codigo in ['AP-CU21-15', 'AP-CU21-18', 'AP-CU21-19']) {
    testWidgets('en el primer intento, un $codigo no deja duda', (t) async {
      await pagar(t, codigo);
      expect(enDuda, findsNothing);
      expect(boton('Comprobar el pago'), findsNothing);
    });
  }
}
