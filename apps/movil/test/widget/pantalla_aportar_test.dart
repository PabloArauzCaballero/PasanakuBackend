import 'dart:convert';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/atomos/superficie_viva.dart';
import 'package:aportaya_diseno/moviles/celebracion_de_exito.dart';
import 'package:aportaya_movil/dominio/cu13_cuenta_propia.dart';
import 'package:aportaya_movil/dominio/puertos/haptica.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligacion_abierta.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligaciones_por_api.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_aportar.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';

const _obligacion = '68a98585-2854-4b71-80fd-5ef490fe60f6';
const _billetera = '11111111-1111-4111-8111-111111111111';
const _ruta = '/aportes/obligaciones/$_obligacion/pago-con-saldo';

/// CU-21 con el saldo de la billetera (F1.L1.M11): la app no elige canal, no escribe
/// referencia ni dicta el monto. El cobro lleva la confirmación con el código y la clave de
/// idempotencia, nada del importe. El servidor está doblado (DOBLE declarado, regla 65): `dioSimulado`.
void main() {
  Future<void> abrir(
    WidgetTester tester,
    dio, {
    String? monto,
    String? estado,
    Haptica? haptica,
  }) async {
    tester.view.physicalSize = const Size(1080, 2280);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      conApp(
        const PantallaAportar(obligacionId: _obligacion),
        dio: dio,
        haptica: haptica,
        // UX-M-02: el monto sale de la cuota leída del servidor (lectura propuesta,
        // servida acá por un doble del puerto), ya no de un parámetro de la ruta.
        extra: [
          puertoDeObligacionesProvider.overrideWithValue(
            _CuotaDe(monto ?? '4.44', estado),
          ),
          cuentaPropiaProvider.overrideWith(
            (_) async => CuentaPropia.fromJson(const {
              'cuentaId': _billetera,
              'moneda': 'BOB',
              'estado': 'ACTIVA',
            }),
          ),
        ],
      ),
    );
    await asentar(tester);
  }

  Map<String, dynamic> pagoOk() =>
      ejemplo('aportes', 'pagarCuotaConSaldo', 'ok')['cuerpo']
          as Map<String, dynamic>;

  testWidgets('sin canal, sin referencia y sin monto editable', (tester) async {
    final (:dio, adaptador: _) = dioSimulado();
    await abrir(tester, dio);
    expect(find.textContaining('4,44'), findsWidgets);
    expect(find.byType(TextField), findsNothing);
    expect(find.text('Cómo pagás'), findsNothing);
    expect(
      find.textContaining('Se paga con el saldo de tu billetera'),
      findsOneWidget,
    );
    // «Aportar» es pagar algo que vence: el único botón naranja (A2), habilitado ya.
    expect(find.widgetWithText(Boton, 'Aportar Bs 4,44'), findsOneWidget);
    expect(
      tester.widget<SuperficieViva>(find.byType(SuperficieViva).first).color,
      Tokens.claro.accent,
    );
  });

  testWidgets(
    'correcto: paga solo con la confirmación, con clave, y confirma en palabras',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      Object? cuerpoEnviado = 'sin pedido';
      String? clave;
      adaptador.onPost(_ruta, (s) => s.reply(201, pagoOk()));
      dio.interceptors.add(
        InterceptorsWrapper(
          onRequest: (o, h) {
            // Solo el cobro: después la pantalla puede releer (EJEC-18, GET del pago simulado).
            if (o.path == _ruta) {
              cuerpoEnviado = o.data;
              clave = o.headers['Idempotency-Key'] as String?;
            }
            h.next(o);
          },
        ),
      );
      await abrir(tester, dio);
      conSegundoFactor(adaptador);
      await tester.tap(find.widgetWithText(Boton, 'Aportar Bs 4,44'));
      await asentar(tester);
      await escribirCodigo(tester);
      // Solo la confirmación (aportes 5.1.0): ni monto, ni canal, ni referencia.
      expect(jsonDecode(cuerpoEnviado! as String), {
        'cuentaBilleteraId': _billetera,
        'evidenciaMfa': isA<String>(),
      });
      expect(clave, isNotEmpty);
      expect(find.text('Tu aporte quedó registrado'), findsOneWidget);
      expect(find.textContaining('PENDIENTE'), findsNothing);
    },
  );

  testWidgets(
    'correcto: un pago nuevo celebra con el tilde y vibra una sola vez',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      final haptica = _HapticaContada();
      adaptador.onPost(
        _ruta,
        (s) => s.reply(201, {...pagoOk(), 'esNuevo': true}),
      );
      await abrir(tester, dio, haptica: haptica);
      expect(find.byType(CelebracionDeExito), findsNothing);
      conSegundoFactor(adaptador);
      await tester.tap(find.widgetWithText(Boton, 'Aportar Bs 4,44'));
      await asentar(tester);
      await tester.enterText(
        find
            .descendant(
              of: find.byType(CampoOTP),
              matching: find.byType(TextField),
            )
            .first,
        '123456',
      );
      // La celebración es un diálogo que se cierra solo al terminar: se mira mientras corre.
      await tester.pump(const Duration(milliseconds: 300));
      await tester.pump(const Duration(milliseconds: 100));
      expect(find.byType(CelebracionDeExito), findsOneWidget);
      await tester.pump(const Duration(seconds: 3));
      await asentar(tester);
      expect(find.text('Tu aporte quedó registrado'), findsOneWidget);
      expect(haptica.exitos, 1);
    },
  );

  testWidgets('límite: un pago ya registrado no vuelve a celebrar', (
    tester,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onPost(
      _ruta,
      (s) => s.reply(200, {...pagoOk(), 'esNuevo': false}),
    );
    await abrir(tester, dio);
    conSegundoFactor(adaptador);
    await tester.tap(find.widgetWithText(Boton, 'Aportar Bs 4,44'));
    await asentar(tester);
    await escribirCodigo(tester);
    expect(find.byType(CelebracionDeExito), findsNothing);
    expect(find.text('Tu aporte quedó registrado'), findsOneWidget);
  });

  testWidgets(
    'inválido: si el cobro falla, no hay tilde ni vibración de éxito',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      final haptica = _HapticaContada();
      adaptador.onPost(
        _ruta,
        (s) => s.reply(422, {
          'codigo': 'AP-CU21-03',
          'mensaje': 'x',
          'detalle': {},
          'trazaId': 't',
        }),
      );
      await abrir(tester, dio, haptica: haptica);
      conSegundoFactor(adaptador);
      await tester.tap(find.widgetWithText(Boton, 'Aportar Bs 4,44'));
      await asentar(tester);
      await escribirCodigo(tester);
      expect(find.byType(CelebracionDeExito), findsNothing);
      expect(haptica.exitos, 0);
    },
  );

  testWidgets('límite: la respuesta de un reintento (200) también confirma', (
    tester,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onPost(_ruta, (s) => s.reply(200, pagoOk()));
    await abrir(tester, dio);
    conSegundoFactor(adaptador);
    await tester.tap(find.widgetWithText(Boton, 'Aportar Bs 4,44'));
    await asentar(tester);
    await escribirCodigo(tester);
    expect(find.text('Tu aporte quedó registrado'), findsOneWidget);
  });

  testWidgets(
    'inválido: saldo insuficiente muestra el texto de la app, no el del servidor',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onPost(
        _ruta,
        (s) => s.reply(422, {
          'codigo': 'AP-CU21-03',
          'mensaje': 'saldo insuficiente (texto crudo del servidor)',
          'detalle': {},
          'trazaId': 't',
        }),
      );
      await abrir(tester, dio);
      conSegundoFactor(adaptador);
      await tester.tap(find.widgetWithText(Boton, 'Aportar Bs 4,44'));
      await asentar(tester);
      await escribirCodigo(tester);
      expect(find.textContaining('No te alcanza el saldo'), findsOneWidget);
      expect(find.textContaining('texto crudo'), findsNothing);
      expect(find.text('Tu aporte quedó registrado'), findsNothing);
    },
  );

  testWidgets('límite: con la cuota ya pagada el botón se apaga con motivo', (
    tester,
  ) async {
    final (:dio, adaptador: _) = dioSimulado();
    await abrir(tester, dio, monto: '0.00', estado: 'PAGADO');
    final b = tester.widget<Boton>(find.byType(Boton).last);
    expect(b.onPressed, isNull);
    expect(b.motivoDeBloqueo, 'Ya pagaste esta cuota');
  });

  testWidgets(
    'inválido (doble del gateway): sin la ruta (AP-VAL-05) no deja pagar a ciegas',
    (tester) async {
      tester.view.physicalSize = const Size(1080, 2280);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/aportes/obligaciones/$_obligacion',
        (s) => s.reply(404, {'codigo': 'AP-VAL-05', 'trazaId': 't'}),
      );
      await tester.pumpWidget(
        conApp(const PantallaAportar(obligacionId: _obligacion), dio: dio),
      );
      await asentar(tester);
      expect(
        find.textContaining('no te dejamos pagar a ciegas'),
        findsOneWidget,
      );
      expect(find.textContaining('Bs 0,00'), findsNothing);
      final b = tester.widget<Boton>(find.byType(Boton).last);
      expect(b.onPressed, isNull);
      expect(b.motivoDeBloqueo, 'Todavía no podemos leer tu cuota');
    },
  );
}

/// Doble del puerto: una cuota con la forma REAL de `ObligacionDelParticipante`, pasada por
/// el mismo mapeo que el adaptador. «Pagada» SOLO si el estado es PAGADO (R3-02).
class _CuotaDe implements PuertoDeObligaciones {
  _CuotaDe(this.monto, [this.estado]);
  final String monto;
  final String? estado;
  @override
  Future<ObligacionAbierta> obligacion(String id) async => obligacionDesdeJson({
    'obligacionId': id,
    'grupoId': '00000000-0000-4000-8000-0000000000f1',
    'periodoId': '00000000-0000-4000-8000-0000000000e1',
    'tipo': 'APORTE_PERIODICO',
    'pendiente': {'monto': monto, 'moneda': 'BOB'},
    'estado': estado ?? 'PENDIENTE',
    'vence': '2026-12-05',
  });
  @override
  Future<List<ObligacionAbierta>> abiertas(String p) async => const [];
}

class _HapticaContada implements Haptica {
  int exitos = 0;
  @override
  Future<void> exito() async => exitos++;
  @override
  Future<void> seleccion() async {}
  @override
  Future<void> botonPrimario() async {}
  @override
  Future<void> avisoDeCredencialesIncorrectas() async {}
  @override
  Future<void> errorQueBloqueaDinero() async {}
}
