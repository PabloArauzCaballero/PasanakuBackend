import 'dart:convert';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/alianzas/pantalla_publicacion.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// CORR-C H5.S1.M4 · «Comprar con mi saldo» con hoja de confirmación (CU-139) contra el
/// contrato `comprarAAliado` (publicidad 1.2.0). El servidor es un DOBLE del contrato con la
/// forma real del JSON; la oferta y el aliado son SINTÉTICOS. Doble envío bloqueado, éxito,
/// error accionable (422 y 503, sin perder la hoja) y billetera sin activar.
const _pub = 'c47a0000-0000-4000-8000-0000000000e1';
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _compra = 'c47a0000-0000-4000-8000-0000000000f1';

Map<String, dynamic> _oferta() => {
  'publicacionId': _pub,
  'aliado': {
    'socioId': 'c47a0000-0000-4000-8000-0000000000a1',
    'nombre': 'Aliado de demostración 1',
  },
  'titulo': 'Canasta',
  'descripcion': 'Producto sintético de demostración.',
  'imagenUrl': null,
  'precio': {'monto': '85.00', 'moneda': 'BOB'},
  'entregaEstimadaDias': 2,
  'publicadaDesde': '2026-12-03T12:00:00Z',
  'vigenteHasta': null,
};

Map<String, dynamic> _salida() => {
  'compraId': _compra,
  'publicacionId': _pub,
  'estado': 'RETENIDA',
  'monto': {'monto': '85.00', 'moneda': 'BOB'},
  'venceEn': '2026-12-11T12:00:00Z',
};

/// Cuenta los POST a la compra y guarda la última clave de idempotencia.
class _Contador extends Interceptor {
  int compras = 0;
  final claves = <String?>[];
  Map<String, dynamic>? cuerpo;
  @override
  void onRequest(RequestOptions o, RequestInterceptorHandler h) {
    if (o.method == 'POST' && o.path.endsWith('/publicidad/compras')) {
      compras++;
      claves.add(o.headers['Idempotency-Key'] as String?);
      final d = o.data;
      cuerpo = d is Map
          ? Map<String, dynamic>.from(d)
          : d is String
          ? Map<String, dynamic>.from(jsonDecode(d) as Map)
          : null;
    }
    h.next(o);
  }
}

Future<_Contador> _montar(
  WidgetTester t,
  ({Dio dio, DioAdapter adaptador}) simulado, {
  bool conCuenta = true,
}) async {
  final (:dio, :adaptador) = simulado;
  adaptador.onGet('/publicidad/catalogo/$_pub', (s) => s.reply(200, _oferta()));
  adaptador.onGet(
    '/billetera/cuentas/propia',
    (s) => conCuenta
        ? s.reply(200, {
            'cuentaId': _cuenta,
            'moneda': 'BOB',
            'estado': 'ACTIVA',
          })
        : s.reply(422, {
            'codigo': 'AP-CU13-01',
            'mensaje': 'sin billetera',
            'trazaId': 't',
          }),
    queryParameters: {'moneda': 'BOB'},
  );
  final contador = _Contador();
  dio.interceptors.insert(0, contador);
  final sesion = await sesionActivaDePrueba();
  addTearDown(sesion.dispose);
  t.view.physicalSize = const Size(412, 1600);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  await t.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
        sesionProvider.overrideWithValue(sesion),
      ],
      child: MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: const PantallaPublicacion(publicacionId: _pub),
      ),
    ),
  );
  await asentar(t);
  return contador;
}

Future<void> _abrirHoja(WidgetTester t) async {
  await t.tap(find.byKey(const ValueKey('tienda-comprar')));
  await asentar(t);
  expect(find.text('Confirmá tu compra'), findsOneWidget);
  expect(find.textContaining('hasta 7 días'), findsOneWidget);
}

void main() {
  testWidgets(
    'doble envío bloqueado: dos toques en «Comprar» mandan UNA compra',
    (t) async {
      final simulado = dioSimulado();
      simulado.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(201, _salida(), delay: const Duration(seconds: 1)),
        data: Matchers.any,
      );
      final contador = await _montar(t, simulado);
      await _abrirHoja(t);
      await t.tap(find.text('Comprar'));
      await t.pump(const Duration(milliseconds: 50));
      await t.tap(find.text('Comprar'), warnIfMissed: false);
      await t.pump(const Duration(milliseconds: 50));
      expect(contador.compras, 1);
      await t.pump(const Duration(seconds: 2));
      await asentar(t);
      expect(contador.compras, 1);
      expect(find.text('Compra hecha'), findsOneWidget);
      expect(contador.cuerpo?['cuentaBilleteraId'], _cuenta);
      expect(contador.cuerpo?['montoEsperado'], {
        'monto': '85.00',
        'moneda': 'BOB',
      });
      expect(contador.claves.single, isNotEmpty);
    },
  );

  testWidgets(
    '422 AP-CU139-04: dice qué pasó y qué hacer, y la hoja sigue abierta',
    (t) async {
      final simulado = dioSimulado();
      simulado.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(422, {
          'codigo': 'AP-CU139-04',
          'mensaje': 'crudo del servidor',
          'trazaId': 't',
        }),
        data: Matchers.any,
      );
      await _montar(t, simulado);
      await _abrirHoja(t);
      await t.tap(find.text('Comprar'));
      await asentar(t);
      expect(
        find.text(
          'No te alcanza el saldo disponible. Recargá tu billetera y volvé a intentar.',
        ),
        findsOneWidget,
      );
      expect(find.text('crudo del servidor'), findsNothing);
      expect(find.text('Confirmá tu compra'), findsOneWidget);
    },
  );

  testWidgets(
    '503: el reintento reusa la MISMA clave (no se cobra dos veces)',
    (t) async {
      final simulado = dioSimulado();
      simulado.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(503, {
          'codigo': 'AP-CU139-09',
          'mensaje': 'x',
          'trazaId': 't',
        }),
        data: Matchers.any,
      );
      final contador = await _montar(t, simulado);
      await _abrirHoja(t);
      await t.tap(find.text('Comprar'));
      await asentar(t);
      expect(find.byKey(const ValueKey('compra-error')), findsOneWidget);
      await t.tap(find.text('Comprar'));
      await asentar(t);
      expect(contador.compras, 2);
      expect(contador.claves[0], contador.claves[1]);
    },
  );

  testWidgets('sin billetera activa: lo dice y no manda la compra', (t) async {
    final simulado = dioSimulado();
    final contador = await _montar(t, simulado, conCuenta: false);
    await _abrirHoja(t);
    await t.tap(find.text('Comprar'));
    await asentar(t);
    expect(
      find.text('Para comprar con saldo, tu billetera tiene que estar activa.'),
      findsOneWidget,
    );
    expect(contador.compras, 0);
  });
}
