import 'dart:convert';

import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/campos_de_cuenta.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_por_api.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/errores_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/puerto_del_cobro.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// El adaptador REAL de «Cobrar mi turno» con el cliente generado de entregas.yaml 2.4.0,
/// contra un Dio simulado con los interceptores de la app. Datos sintéticos.
const _grupo = 'c6900000-0000-4000-8000-0000000000f1';
const _ruta = '/entregas/mi-cobro';

Map<String, Object?> _dinero(String m, [String moneda = 'BOB']) => {
  'monto': m,
  'moneda': moneda,
};

Map<String, Object?> _cuerpo({
  Map<String, Object?>? neto,
  String? brutoMonto,
}) => {
  'grupoId': _grupo,
  'turnoId': '00000000-0000-4000-8000-0000000000a1',
  'turnoNumero': null,
  'cuentaDestino': {
    'cuentaId': '00000000-0000-4000-8000-0000000000c1',
    'numeroEnmascarado': '****4821',
    'entidadFinanciera': null,
    'estado': 'PENDIENTE',
    'disponibleDesde': null,
  },
  'entrega': {
    'entregaId': '00000000-0000-4000-8000-0000000000e1',
    'estado': 'EN_PROCESO_DESEMBOLSO',
    'fechaProgramada': '2026-12-05',
    'fechaEntrega': null,
    'moneda': 'BOB',
    'bruto': _dinero(brutoMonto ?? '6000.00'),
    'totalDeducciones': _dinero('0.30'),
    'neto': ?neto,
    'deducciones': [
      {
        'tipo': 'COSTO_TRANSFERENCIA',
        'descripcion': 'Costo de la transferencia',
        'monto': _dinero('0.30'),
        'esObligatoria': true,
      },
    ],
  },
};

Future<Object> _falla(int estado, Object cuerpo) async {
  final (:dio, :adaptador) = dioSimulado();
  adaptador.onGet(
    _ruta,
    (s) => s.reply(estado, cuerpo),
    queryParameters: {'grupoId': _grupo},
  );
  try {
    await CobroPorApi(dio).miCobro(_grupo);
  } catch (e) {
    return e;
  }
  fail('se esperaba una falla');
}

Map<String, Object?> _error(String codigo) => {
  'codigo': codigo,
  'mensaje': 'x',
  'trazaId': 't-$codigo',
};

void main() {
  group('GET /entregas/mi-cobro', () {
    test('correcto: forma real 2.4.0, sin pasar por double', () async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        _ruta,
        (s) => s.reply(200, _cuerpo(neto: _dinero('5999.70'))),
        queryParameters: {'grupoId': _grupo},
      );
      final c = await CobroPorApi(dio).miCobro(_grupo);
      expect(c.turnoNumero, isNull);
      expect(c.turnoId, isNotNull);
      expect(c.sinTurno, isFalse);
      expect(c.cuenta!.numeroEnmascarado, '****4821');
      expect(c.entrega!.neto.monto, '5999.70');
      expect(c.entrega!.moneda, 'BOB');
      expect(c.entrega!.deducciones.single.monto.monto, '0.30');
    });

    test('límite: 404 AP-VAL-05 es «lectura no disponible»', () async {
      expect(
        await _falla(404, _error('AP-VAL-05')),
        isA<LecturaDelCobroNoDisponible>(),
      );
    });

    test('inválido (R3-18): otro 404 NO es «lectura no disponible»', () async {
      final e = await _falla(404, _error('AP-GEN-404'));
      expect(e, isNot(isA<LecturaDelCobroNoDisponible>()));
      expect(e, isA<ErrorDeApi>().having((x) => x.estado, 'estado', 404));
    });

    test('inválido: 403 AP-CU22-19 → solo integrantes (rechazo)', () async {
      expect(
        await _falla(403, _error('AP-CU22-19')),
        isA<RechazoDelCobro>().having(
          (x) => x.mensaje,
          'mensaje',
          'Solo los integrantes del grupo ven su cobro.',
        ),
      );
    });

    test('inválido: 503 AP-CU22-18 → pertenencia no confirmada', () async {
      expect(
        await _falla(503, _error('AP-CU22-18')),
        isA<PertenenciaNoConfirmada>().having(
          (x) => x.trazaId,
          'traza',
          't-AP-CU22-18',
        ),
      );
    });

    test('inválido (R3-02): neto ausente → CobroIlegible, no 0.00', () async {
      expect(await _falla(200, _cuerpo()), isA<CobroIlegible>());
    });

    test('inválido (R3-02): moneda ausente → CobroIlegible, no BOB', () async {
      expect(
        await _falla(200, _cuerpo(neto: {'monto': '5999.70'})),
        isA<CobroIlegible>(),
      );
    });

    test('inválido (R3-02): monto con formato local → CobroIlegible', () async {
      expect(
        await _falla(
          200,
          _cuerpo(neto: _dinero('5999.70'), brutoMonto: '6.000,00'),
        ),
        isA<CobroIlegible>(),
      );
    });

    test('inválido (R3-26): neto en otra moneda → CobroIlegible', () async {
      expect(
        await _falla(200, _cuerpo(neto: _dinero('5999.70', 'USD'))),
        isA<CobroIlegible>(),
      );
    });
  });

  group('cuenta destino (POST /cuentas-bancarias)', () {
    test('correcto: registra sin cifrar del lado de la app', () async {
      final (:dio, :adaptador) = dioSimulado();
      final rutas = <String>[];
      Object? cuerpo;
      dio.interceptors.insert(
        0,
        InterceptorsWrapper(
          onRequest: (o, h) {
            rutas.add(o.path);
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
      // R3-04: la app nunca llama a la verificación.
      expect(rutas.where((r) => r.contains('verificacion')), isEmpty);
    });

    test(
      'inválido: 422 AP-CU18-01 llega como ErrorDeApi con su código',
      () async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onPost(
          '/cuentas-bancarias',
          (s) => s.reply(422, _error('AP-CU18-01')),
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
      'límite: 503 AP-CU18-19 dice que no se pudo comprobar y no señala un campo',
      () async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onPost(
          '/cuentas-bancarias',
          (s) => s.reply(503, _error('AP-CU18-19')),
          data: Matchers.any,
        );
        await expectLater(
          CobroPorApi(dio).registrarCuenta(
            const DatosDeCuenta(
              tipo: TipoDeCuenta.ahorro,
              entidadFinanciera: 'B',
              numeroCuenta: '10000004821',
              titularNombre: 'Ana Quispe',
              titularDocumento: '1',
              moneda: 'BOB',
            ),
          ),
          throwsA(
            isA<ErrorDeApi>()
                .having((e) => e.codigo, 'codigo', 'AP-CU18-19')
                .having((e) => e.mensaje, 'mensaje', contains('más tarde'))
                .having((e) => e.mensaje, 'mensaje', isNot(contains('nombre'))),
          ),
        );
        expect(campoDelRechazo('AP-CU18-19'), isNull);
      },
    );
  });

  // CORR-A H2 · la cuenta del perfil y su validación simulada (entregas.yaml 2.13.0).
  group('mi cuenta de cobro', () {
    const cuenta = '00000000-0000-4000-8000-0000000000c1';

    test('correcto: la lectura trae solo el enmascarado', () async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/cuentas-bancarias/mia',
        (s) => s.reply(200, {
          'cuenta': {
            'cuentaId': cuenta,
            'numeroEnmascarado': '****4821',
            'entidadFinanciera': 'Banco de prueba',
            'estado': 'VERIFICADA',
            'disponibleDesde': '2026-12-02T15:00:00Z',
          },
        }),
      );
      final c = await CobroPorApi(dio).miCuenta();
      expect(c!.numeroEnmascarado, '****4821');
      expect(c.estado, EstadoDeCuenta.verificada);
      expect(c.disponibleDesde, DateTime.utc(2026, 12, 2, 15));
    });

    test('límite: sin cuenta todavía es null, no un error', () async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet('/cuentas-bancarias/mia', (s) => s.reply(200, {}));
      expect(await CobroPorApi(dio).miCuenta(), isNull);
    });

    test(
      'correcto: la validación simulada devuelve la cuenta verificada',
      () async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onPost(
          '/cuentas-bancarias/$cuenta/verificacion-de-prueba',
          (s) => s.reply(200, {
            'cuentaId': cuenta,
            'numeroEnmascarado': '****4821',
            'estado': 'VERIFICADA',
            'disponibleDesde': '2026-12-02T15:00:00Z',
            'esNueva': true,
          }),
        );
        final c = await CobroPorApi(dio).validarDePrueba(cuenta);
        expect(c!.estado, EstadoDeCuenta.verificada);
        expect(c.disponibleDesde, isNotNull);
      },
    );

    test(
      'límite: sin el doble (404, producción) no hay nada que simular',
      () async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onPost(
          '/cuentas-bancarias/$cuenta/verificacion-de-prueba',
          (s) => s.reply(404, _error('AP-VAL-05')),
        );
        expect(await CobroPorApi(dio).validarDePrueba(cuenta), isNull);
      },
    );

    test(
      'inválido: 422 AP-CU18-01 (cuenta ajena) llega como ErrorDeApi',
      () async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onPost(
          '/cuentas-bancarias/$cuenta/verificacion-de-prueba',
          (s) => s.reply(422, _error('AP-CU18-01')),
        );
        await expectLater(
          CobroPorApi(dio).validarDePrueba(cuenta),
          throwsA(
            isA<ErrorDeApi>().having((e) => e.codigo, 'codigo', 'AP-CU18-01'),
          ),
        );
      },
    );
  });
}
