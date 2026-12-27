import 'dart:convert';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/campo_de_seleccion.dart';
import 'package:aportaya_diseno/atomos/campo_monto.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/moleculas/campo_de_fecha.dart';
import 'package:aportaya_movil/pantallas/pasanaku/crear_grupo_plan.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_crear_grupo.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import 'ayudas_crear_grupo.dart';

/// Auditoría UX-M-03 / UX-M-05 / UX-M-15: cupos, día de cobro e inicio los elige la
/// persona (con el valor sugerido a la vista), el resumen dice lo que se va a enviar,
/// lo enviado es exactamente lo elegido, y un 422 que señala un dato aparece en su campo.
/// Backend simulado con `http_mock_adapter` (doble declarado del contrato `grupos.yaml`).
void main() {
  late List<Map<String, dynamic>> cuerpos;

  Future<DioAdapter> montar(
    WidgetTester tester, {
    int estado = 201,
    Map<String, dynamic>? respuesta,
    List<Override> extra = const [],
  }) async {
    tester.view.physicalSize = const Size(1080, 7000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    cuerpos = [];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.method == 'POST' && o.path == '/grupos') {
            final d = o.data;
            cuerpos.add(
              Map<String, dynamic>.from(
                (d is String ? jsonDecode(d) : d) as Map,
              ),
            );
          }
          h.next(o);
        },
      ),
    );
    adaptador.onPost(
      '/grupos',
      (s) => s.reply(
        estado,
        respuesta ?? ejemplo('grupos', 'crearGrupo', 'ok')['cuerpo'],
      ),
      data: Matchers.any,
    );
    await tester.pumpWidget(
      conApp(const PantallaCrearGrupo(), dio: dio, extra: extra),
    );
    await asentar(tester);
    await tester.pump();
    final campos = find.byType(EditableText);
    await tester.enterText(campos.at(0), 'Grupo de prueba');
    await tester.enterText(campos.at(1), '100,00');
    await tester.pump();
    return adaptador;
  }

  Future<void> elegir(
    WidgetTester tester,
    Finder campo,
    String busqueda,
    String opcion,
  ) async {
    await tester.ensureVisible(campo);
    await tester.pumpAndSettle();
    await tester.tap(campo);
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField).last, busqueda);
    await tester.pumpAndSettle();
    await tester.tap(find.text(opcion, findRichText: true).last);
    await tester.pumpAndSettle();
  }

  Future<void> crear(WidgetTester tester) async {
    await tester.tap(find.widgetWithText(Boton, 'Crear grupo'));
    await asentar(tester);
  }

  String dia(DateTime f) => f.toIso8601String().substring(0, 10);

  testWidgets('los valores sugeridos se ven y son los que se envían', (
    tester,
  ) async {
    await montar(tester);
    await siguientePaso(tester);
    expect(find.text('$cuposSugeridos personas'), findsOneWidget);
    expect(find.text('El $diaDeCobroSugerido'), findsOneWidget);
    final inicio = inicioSugerido();
    await siguientePaso(tester);
    expect(
      find.textContaining(
        '10 personas · Bs 100,00 por mes · 10 meses · empieza el '
        '${Fecha.formatearDia(inicio)} · el pozo de cada turno es Bs 1.000,00, antes de descuentos',
      ),
      findsOneWidget,
    );
    await crear(tester);
    expect(cuerpos, hasLength(1));
    expect(cuerpos.single['cupos'], 10);
    expect(cuerpos.single['diaCobro'], 5);
    expect(
      (cuerpos.single['fechaDeInicio'] as String),
      startsWith(dia(inicio)),
    );
  });

  testWidgets('correcto: lo enviado es lo elegido y el resumen lo dice', (
    tester,
  ) async {
    await montar(tester);
    await siguientePaso(tester);
    await elegir(tester, find.text('10 personas'), '12', '12 personas');
    await elegir(tester, find.text('El 5'), '15', 'El 15');
    final diaDeFecha = find.descendant(
      of: find.byType(CampoDeFecha),
      matching: find.byType(CampoDeSeleccion<int>),
    );
    await elegir(tester, diaDeFecha.first, '20', '20');
    final s = inicioSugerido();
    final elegida = DateTime(s.year, s.month, 20);
    await siguientePaso(tester);
    expect(
      find.textContaining(
        '12 personas · Bs 100,00 por mes · 12 meses · empieza el '
        '${Fecha.formatearDia(elegida)} · el pozo de cada turno es Bs 1.200,00, antes de descuentos',
      ),
      findsOneWidget,
    );
    await crear(tester);
    expect(cuerpos, hasLength(1));
    final c = cuerpos.single;
    expect(c['cupos'], 12);
    expect(c['diaCobro'], 15);
    expect((c['fechaDeInicio'] as String), startsWith(dia(elegida)));
    expect((c['montoAporte'] as Map)['monto'], '100.00');
  });

  testWidgets('límite: 3 personas y el día 28 se envían tal cual', (
    tester,
  ) async {
    await montar(tester);
    await siguientePaso(tester);
    await elegir(tester, find.text('10 personas'), '3', '3 personas');
    await elegir(tester, find.text('El 5'), '28', 'El 28');
    await siguientePaso(tester);
    expect(
      find.textContaining(
        'el pozo de cada turno es Bs 300,00, antes de descuentos',
      ),
      findsOneWidget,
    );
    await crear(tester);
    expect(cuerpos.single['cupos'], 3);
    expect(cuerpos.single['diaCobro'], 28);
  });

  testWidgets('límite: 40 personas es el tope y no se ofrece 41 ni 2', (
    tester,
  ) async {
    await montar(tester);
    await siguientePaso(tester);
    final cupos = tester.widget<CampoDeSeleccion<int>>(
      find.byType(CampoDeSeleccion<int>).first,
    );
    expect(cupos.opciones.first.valor, 3);
    expect(cupos.opciones.last.valor, 40);
    final dias = tester.widget<CampoDeSeleccion<int>>(
      find.byType(CampoDeSeleccion<int>).at(1),
    );
    expect(dias.opciones.map((o) => o.valor), [
      for (var i = 1; i <= 28; i++) i,
    ]);
    await elegir(tester, find.text('10 personas'), '40', '40 personas');
    await siguientePaso(tester);
    expect(
      find.textContaining(
        'el pozo de cada turno es Bs 4.000,00, antes de descuentos',
      ),
      findsOneWidget,
    );
    await crear(tester);
    expect(cuerpos.single['cupos'], 40);
  });

  testWidgets(
    'inválido: 422 AP-CU20-07 por el aporte se ve en el campo monto y se conserva lo escrito',
    (tester) async {
      await montar(
        tester,
        estado: 422,
        respuesta: {
          'codigo': 'AP-CU20-07',
          'mensaje': 'Tu etapa todavia no desbloquea un grupo asi.',
          'detalle': {'cuposMax': 12, 'aporteMax': '50.00', 'moneda': 'BOB'},
          'trazaId': 'traza-m15',
        },
      );
      await siguientePaso(tester, veces: 2);
      await crear(tester);
      // El rechazo señala el monto: la pantalla lleva al paso donde está el campo.
      const motivo =
          'Tu etapa permite aportes de hasta Bs 50,00. Bajá el monto.';
      expect(
        find.descendant(
          of: find.byType(CampoMonto),
          matching: find.text(motivo),
        ),
        findsOneWidget,
      );
      expect(find.textContaining('Tu etapa permite grupos'), findsNothing);
      expect(find.textContaining('Revisá lo marcado'), findsOneWidget);
      expect(find.textContaining('traza-m15'), findsOneWidget);
      expect(
        find.byWidgetPredicate(
          (w) => w is EditableText && w.controller.text == 'Grupo de prueba',
        ),
        findsOneWidget,
      );
      expect(find.text('100,00'), findsOneWidget);
      expect(find.widgetWithText(Boton, 'Continuar'), findsOneWidget);

      // Al corregir el monto, el motivo del campo se va.
      await tester.enterText(find.byType(EditableText).at(1), '40,00');
      await tester.pumpAndSettle();
      expect(find.text(motivo), findsNothing);
      expect(find.textContaining('Revisá lo marcado'), findsNothing);
      expect(find.textContaining('traza-'), findsNothing);
      // Lo elegido en el plan se conserva al volver a ese paso, y «Crear grupo» sigue ahí.
      await siguientePaso(tester);
      expect(find.text('10 personas'), findsOneWidget);
      await siguientePaso(tester);
      expect(find.widgetWithText(Boton, 'Crear grupo'), findsOneWidget);
    },
  );

  testWidgets('inválido: 422 AP-CU20-07 por cupos se ve en el campo de cupos', (
    tester,
  ) async {
    await montar(
      tester,
      estado: 422,
      respuesta: {
        'codigo': 'AP-CU20-07',
        'mensaje': 'Tu etapa todavia no desbloquea un grupo asi.',
        'detalle': {'cuposMax': 8, 'aporteMax': '500.00', 'moneda': 'BOB'},
        'trazaId': 'traza-m15b',
      },
    );
    await siguientePaso(tester, veces: 2);
    await crear(tester);
    expect(
      find.descendant(
        of: find.byType(CampoDeSeleccion<int>).first,
        matching: find.text(
          'Tu etapa permite grupos de hasta 8 personas. Elegí 8 o menos.',
        ),
      ),
      findsOneWidget,
    );
    expect(find.textContaining('Tu etapa permite aportes'), findsNothing);
  });

  testWidgets(
    'R3-33: el inicio sugerido sale del reloj de la sesión, no del reloj del sistema',
    (tester) async {
      // Una fecha que no puede coincidir con el día en que corre la prueba.
      final hoy = DateTime(2030, 1, 31, 10);
      await montar(
        tester,
        extra: [relojDeSesionProvider.overrideWithValue(() => hoy)],
      );
      final esperado = DateTime(2030, 2, 7);
      await siguientePaso(tester, veces: 2);
      expect(
        find.textContaining('empieza el ${Fecha.formatearDia(esperado)}'),
        findsOneWidget,
      );
      await crear(tester);
      expect(
        cuerpos.single['fechaDeInicio'] as String,
        startsWith('2030-02-07'),
      );
    },
  );
}
