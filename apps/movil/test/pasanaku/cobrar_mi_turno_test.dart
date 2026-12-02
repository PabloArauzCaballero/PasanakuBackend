import 'dart:convert';

import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_por_api.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_simulado.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/proveedores_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/puerto_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_cobrar_mi_turno.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// «Cobrar mi turno» (M-01, EJEC-3). La lectura `GET /entregas/mi-cobro` es PROPUESTA: la
/// pantalla se prueba contra el DOBLE declarado en tres niveles (regla 65), y el adaptador
/// real contra un Dio simulado con las rutas que SÍ existen en entregas.yaml.
/// Datos sintéticos: ningún número ni nombre es de una persona.
const _grupo = 'c6900000-0000-4000-8000-0000000000f1';
final _ahora = DateTime.utc(2026, 12, 1, 15);

Future<void> _montar(
  WidgetTester tester,
  PuertoDelCobro puerto, {
  Size tamano = const Size(390, 1600),
}) async {
  tester.view.physicalSize = tamano;
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final (:dio, adaptador: _) = dioSimulado();
  await tester.pumpWidget(
    conApp(
      const PantallaCobrarMiTurno(
        grupoId: _grupo,
        nombre: 'Pasanaku del barrio',
      ),
      dio: dio,
      extra: [
        puertoDelCobroProvider.overrideWithValue(puerto),
        relojDeSesionProvider.overrideWithValue(() => _ahora),
      ],
    ),
  );
  await asentar(tester);
}

void main() {
  group('pantalla contra el doble', () {
    testWidgets('correcto: pozo, cada descuento con su línea y el neto', (
      tester,
    ) async {
      await _montar(tester, CobroSimulado(EscenarioDelCobro.correcto));
      expect(find.text('Tu turno es el 3'), findsOneWidget);
      expect(find.text('Lista para recibir'), findsOneWidget);
      expect(find.text('Pozo de tu turno'), findsOneWidget);
      expect(find.text('Tu aporte de este periodo'), findsOneWidget);
      expect(find.text('Costo de la transferencia a tu banco'), findsOneWidget);
      expect(find.textContaining('5.495,00'), findsOneWidget);
      expect(find.textContaining('-Bs'), findsNWidgets(2));
      // El paso actual de la línea de tiempo y la fecha de calendario sin corrimiento.
      expect(find.text('Autorizada'), findsWidgets);
      expect(find.text('Programada para el 5 dic 2026'), findsOneWidget);
    });

    testWidgets(
      'límite: sin cuenta muestra el formulario; sin descuentos lo dice',
      (tester) async {
        await _montar(tester, CobroSimulado(EscenarioDelCobro.limite));
        expect(find.text('Guardar cuenta'), findsOneWidget);
        expect(
          find.text('Sin descuentos: te llega el pozo entero.'),
          findsOneWidget,
        );
        expect(find.textContaining('0,10'), findsWidgets);
      },
    );

    testWidgets(
      'límite: neto cero explica por qué y la entrega bloqueada avisa',
      (tester) async {
        await _montar(tester, CobroSimulado(EscenarioDelCobro.netoCero));
        expect(find.textContaining('no te llega dinero'), findsOneWidget);
        expect(find.text('Falta completar el pozo'), findsWidgets);
        expect(find.text('Espera de seguridad'), findsOneWidget);
      },
    );

    testWidgets('vacío: sin turno orienta y deja registrar la cuenta', (
      tester,
    ) async {
      await _montar(tester, CobroSimulado(EscenarioDelCobro.sinTurno));
      expect(find.text('Todavía no hay turnos'), findsOneWidget);
      expect(
        find.textContaining('cuando el grupo tenga su orden de cobro'),
        findsWidgets,
      );
      expect(find.text('Guardar cuenta'), findsOneWidget);
    });

    testWidgets('inválido: el servicio falla y se ofrece reintentar', (
      tester,
    ) async {
      await _montar(tester, CobroSimulado(EscenarioDelCobro.invalido));
      expect(find.text('Volver a intentar'), findsOneWidget);
      expect(find.text('Pozo de tu turno'), findsNothing);
    });

    testWidgets(
      'registrar y confirmar: valida campos, guarda y empieza la espera',
      (tester) async {
        await _montar(tester, CobroSimulado(EscenarioDelCobro.sinTurno));
        await tester.ensureVisible(find.text('Guardar cuenta'));
        await tester.tap(find.text('Guardar cuenta'));
        await tester.pump();
        expect(find.text('Completá este dato.'), findsWidgets);

        final campos = find.byType(EditableText);
        await tester.enterText(campos.at(0), 'Banco de prueba');
        await tester.enterText(campos.at(1), '1234');
        await tester.enterText(campos.at(2), 'Persona Sintética');
        await tester.enterText(campos.at(3), '0000000');
        await tester.ensureVisible(find.text('Guardar cuenta'));
        await tester.tap(find.text('Guardar cuenta'));
        await tester.pump();
        expect(
          find.text('El número tiene que tener al menos 6 dígitos.'),
          findsOneWidget,
        );

        await tester.enterText(campos.at(1), '10000004821');
        await tester.ensureVisible(find.text('Guardar cuenta'));
        await tester.tap(find.text('Guardar cuenta'));
        await asentar(tester);
        expect(
          find.text('Falta confirmar que la cuenta es tuya'),
          findsOneWidget,
        );
        expect(find.textContaining('4821'), findsWidgets);

        await tester.ensureVisible(find.text('Confirmar que la cuenta es mía'));
        await tester.tap(find.text('Confirmar que la cuenta es mía'));
        await asentar(tester);
        expect(find.text('Espera de seguridad'), findsOneWidget);
        expect(find.text('Va a poder recibir desde'), findsOneWidget);
      },
    );
  });

  testWidgets(
    'límite real: sin la lectura (404) se avisa y se puede registrar la cuenta igual',
    (tester) async {
      tester.view.physicalSize = const Size(390, 1600);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        rutaPropuestaDeMiCobro,
        (s) => s.reply(404, {'codigo': 'AP-VAL-05', 'trazaId': 't'}),
        queryParameters: {'grupoId': _grupo},
      );
      await tester.pumpWidget(
        conApp(const PantallaCobrarMiTurno(grupoId: _grupo), dio: dio),
      );
      await asentar(tester);
      expect(
        find.textContaining('Todavía no podemos mostrarte el detalle'),
        findsOneWidget,
      );
      expect(find.text('Guardar cuenta'), findsOneWidget);
      // Ningún turno ni entrega inventados.
      expect(find.textContaining('Tu turno es'), findsNothing);
      expect(find.text('Pozo de tu turno'), findsNothing);
    },
  );

  group('adaptador real (rutas de entregas.yaml)', () {
    test(
      'correcto: registrar llama a POST /cuentas-bancarias sin cifrado',
      () async {
        final (:dio, :adaptador) = dioSimulado();
        Object? cuerpo;
        dio.interceptors.insert(
          0,
          InterceptorsWrapper(
            onRequest: (o, h) {
              cuerpo = o.data is String ? jsonDecode(o.data as String) : o.data;
              h.next(o);
            },
          ),
        );
        adaptador.onPost(
          '/cuentas-bancarias',
          (s) => s.reply(201, {
            'cuentaId': '00000000-0000-4000-8000-0000000000c9',
            'numeroEnmascarado': '****4821',
            'estado': 'PENDIENTE',
            'esNueva': true,
          }),
          data: Matchers.any,
        );
        final c = await CobroPorApi(dio).registrarCuenta(
          const DatosDeCuenta(
            tipo: TipoDeCuenta.ahorro,
            entidadFinanciera: ' Banco de prueba ',
            numeroCuenta: '1000 0004 821',
            titularNombre: 'Persona Sintética',
            titularDocumento: '0000000',
            moneda: 'BOB',
          ),
        );
        expect(c.numeroEnmascarado, '****4821');
        final m = cuerpo! as Map;
        expect(m['numeroCuenta'], '10000004821');
        expect(m.containsKey('numeroCifrado'), isFalse);
        expect(m['tipoCuenta'], 'AHORRO');
      },
    );

    test(
      'inválido: 422 AP-CU18-01 llega como ErrorDeApi con su código',
      () async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onPost(
          '/cuentas-bancarias',
          (s) => s.reply(422, {
            'codigo': 'AP-CU18-01',
            'mensaje': 'x',
            'trazaId': 't',
          }),
          data: Matchers.any,
        );
        await expectLater(
          CobroPorApi(dio).registrarCuenta(
            const DatosDeCuenta(
              tipo: TipoDeCuenta.ahorro,
              entidadFinanciera: 'B',
              numeroCuenta: '10000004821',
              titularNombre: 'Otra persona',
              titularDocumento: '1',
              moneda: 'BOB',
            ),
          ),
          throwsA(
            isA<ErrorDeApi>()
                .having((e) => e.codigo, 'codigo', 'AP-CU18-01')
                .having((e) => e.mensaje, 'mensaje', contains('a tu nombre')),
          ),
        );
      },
    );

    test(
      'límite: la lectura propuesta ausente (404) no se presenta como «sin cobro»',
      () async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          rutaPropuestaDeMiCobro,
          (s) => s.reply(404, {'codigo': 'AP-GEN-404', 'trazaId': 't'}),
          queryParameters: {'grupoId': _grupo},
        );
        await expectLater(
          CobroPorApi(dio).miCobro(_grupo),
          throwsA(isA<LecturaDelCobroNoDisponible>()),
        );
      },
    );

    test(
      'correcto: la lectura propuesta se interpreta sin pasar por double',
      () {
        final c = miCobroDesdeJson({
          'grupoId': _grupo,
          'turnoNumero': 2,
          'cuentaDestino': null,
          'entrega': {
            'entregaId': 'e',
            'estado': 'EN_PROCESO_DESEMBOLSO',
            'bruto': {'monto': '6000.00', 'moneda': 'BOB'},
            'totalDeducciones': {'monto': '0.30', 'moneda': 'BOB'},
            'neto': {'monto': '5999.70', 'moneda': 'BOB'},
            'deducciones': [
              {
                'tipo': 'COMISION_PLATAFORMA',
                'descripcion': 'Comisión',
                'monto': {'monto': '0.30', 'moneda': 'BOB'},
              },
            ],
          },
        });
        expect(c.entrega!.neto.monto, '5999.70');
        expect(c.entrega!.deducciones.single.monto.monto, '0.30');
        expect(c.cuenta, isNull);
      },
    );
  });
}
