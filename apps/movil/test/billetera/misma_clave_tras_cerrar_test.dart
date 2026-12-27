import 'dart:async';
import 'dart:convert';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/dominio/cu10_seguimiento_de_recarga.dart'
    show ahoraProvider;
import 'package:aportaya_movil/dominio/cu12_cobro_por_qr.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_pagar_qr.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_transferir.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';
import '../rendimiento/red_simulada.dart' show sesionConUsuario;

/// Condiciones 284 y 181: reintentar un retiro, una transferencia o un pago por QR es siempre la
/// MISMA operación, aunque se cierre la app o no haya respuesta. «Cerrar» destruye todo lo que
/// vive en memoria; solo queda el almacén del teléfono. El servidor es un DOBLE declarado que hace
/// una operación por clave, como el real. Datos SINTÉTICOS.
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _destino = '7d7d7d7d-1111-4111-8111-7d7d7d7d7d7d';
const _qr = '51759af8-db57-446a-875d-dc16e2ccd3f6';
const _ana = 'b8000000-0000-4000-8000-0000000000a1';
const _beto = 'b8000000-0000-4000-8000-0000000000b2';

enum _Acto { retiro, transferencia, qr }

enum _Red { bien, seCortaAntes, seCortaDespues, caida }

Map<String, dynamic> _bs(String m) => {'monto': m, 'moneda': 'BOB'};

void main() {
  late AlmacenEnMemoria telefono;
  late DateTime ahora;
  late _Red red;

  /// Clave → lo que se hizo con ella.
  late Map<String, DateTime> hechas;
  late List<String> claves;
  late List<Map<String, dynamic>> desafios;

  /// El servidor la hizo pero sus listas todavía no la muestran.
  late bool listasAtrasadas;
  late String estadoDelRetiro;

  /// El servidor recibió el código y todavía no contestó.
  Completer<void>? verificacion;

  setUp(() {
    telefono = AlmacenEnMemoria();
    ahora = DateTime.utc(2026, 12, 26, 15);
    red = _Red.bien;
    hechas = {};
    claves = [];
    desafios = [];
    listasAtrasadas = false;
    estadoDelRetiro = 'AUTORIZADA';
    verificacion = null;
  });

  void servidor(RequestOptions o, RequestInterceptorHandler h) {
    void sinRed() => h.reject(
      DioException.connectionError(requestOptions: o, reason: 'corte'),
      true,
    );
    void ok(Object datos) =>
        h.resolve(Response(requestOptions: o, statusCode: 200, data: datos));
    if (o.path == '/sesiones/desafios') {
      desafios.add(Map<String, dynamic>.from(o.data as Map));
      return h.next(o);
    }
    final espera = verificacion;
    if (o.path.endsWith('/verificacion') && espera != null) {
      verificacion = null;
      espera.future.then((_) => h.next(o)).ignore();
      return;
    }
    final mueve = const {
      '/billetera/retiros',
      '/billetera/transferencias',
      '/billetera/qr/pagos',
    }.contains(o.path);
    if (red == _Red.caida && (mueve || o.method == 'GET')) return sinRed();
    if (o.path == '/billetera/$_cuenta/movimientos') {
      return ok({
        'cuentaId': _cuenta,
        'movimientos': [
          if (!listasAtrasadas)
            for (final (i, cuando) in hechas.values.indexed)
              {
                'id': '00000000-0000-4000-8000-00000000000$i',
                'sentido': 'DEBITO',
                'monto': _bs('50.00'),
                'saldoDisponiblePosterior': _bs('100.00'),
                'saldoRetenidoPosterior': _bs('0.00'),
                'glosa': 'Salida de prueba',
                'registradoEn': cuando.toIso8601String(),
              },
        ],
      });
    }
    if (o.path == '/billetera/$_cuenta/retiros') {
      return ok({
        'items': [
          if (!listasAtrasadas)
            for (final cuando in hechas.values)
              {
                ...miRetiroJson(estado: estadoDelRetiro),
                'solicitadoEn': cuando.toIso8601String(),
              },
        ],
      });
    }
    if (!mueve) return h.next(o);
    final clave = o.headers['Idempotency-Key'] as String;
    claves.add(clave);
    if (red == _Red.seCortaAntes) return sinRed();
    hechas.putIfAbsent(clave, () => ahora);
    if (red == _Red.seCortaDespues) return sinRed();
    ok(switch (o.path) {
      '/billetera/retiros' => {
        'ordenRetiroId': '55555555-5555-4555-8555-555555555555',
        'estado': 'AUTORIZADA',
        'costoRetiro': _bs('1.00'),
        'montoNeto': _bs('49.00'),
        'retencionId': _destino,
      },
      '/billetera/transferencias' => ejemplo(
        'nucleo-financiero',
        'transferirSaldo',
        'ok',
      )['cuerpo'],
      _ => {
        'transaccionId': _destino,
        'qrId': _qr,
        'monto': _bs('50.00'),
        'destinatario': '****4321',
        'saldoDespues': _bs('305.00'),
        'pagadoEn': ahora.toIso8601String(),
      },
    });
  }

  Future<void> abrir(
    WidgetTester t,
    _Acto acto, {
    String usuario = _ana,
  }) async {
    t.view.physicalSize = const Size(412, 1500);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    dio.interceptors.insert(0, InterceptorsWrapper(onRequest: servidor));
    conRetiroDisponible(adaptador);
    conSegundoFactor(adaptador, ahora: ahora);
    adaptador
      ..onPost(
        '/billetera/transferencias/destino',
        (s) => s.reply(200, {
          'destinoDeConfirmacion': _destino,
          'destinatario': '****4321',
        }),
      )
      ..onGet(
        '/billetera/cuentas/propia',
        (s) => s.reply(200, {
          'cuentaId': _cuenta,
          'moneda': 'BOB',
          'estado': 'ACTIVA',
        }),
      )
      ..onGet(
        '/billetera/$_cuenta/saldo',
        (s) => s.reply(200, {
          'cuentaId': _cuenta,
          'disponible': _bs('350.00'),
          'retenido': _bs('0.00'),
          'alCorteDe': '2026-12-26T12:00:00Z',
        }),
      )
      ..onPost(
        '/billetera/qr/lecturas',
        (s) => s.reply(200, {
          'qrId': _qr,
          'clase': 'INTERNO',
          'modalidad': 'DINAMICO',
          'destinatario': '****4321',
          'destinoDeConfirmacion': _qr,
          'monto': _bs('50.00'),
        }),
      );
    final sesion = await sesionConUsuario(usuario);
    await t.pumpWidget(
      KeyedSubtree(
        key: UniqueKey(),
        child: conApp(
          switch (acto) {
            _Acto.retiro => const PantallaRetirar(cuentaId: _cuenta),
            _Acto.transferencia => const PantallaTransferir(
              cuentaOrigenId: _cuenta,
            ),
            _Acto.qr => const PantallaPagarQr(),
          },
          dio: dio,
          movimientoReducido: true,
          almacen: telefono,
          extra: [
            sesionProvider.overrideWithValue(sesion),
            ahoraProvider.overrideWithValue(() => ahora),
            relojDeSesionProvider.overrideWithValue(() => ahora),
          ],
        ),
      ),
    );
    if (acto == _Acto.qr) {
      ProviderScope.containerOf(t.element(find.byType(PantallaPagarQr)))
          .read(qrPorPagarProvider.notifier)
          .tomar('PSNK1.${'a' * 22}.${'B' * 22}');
    }
    await asentar(t);
  }

  Future<void> cerrar(WidgetTester t) async {
    await t.pumpWidget(const SizedBox.shrink());
    await t.pump();
  }

  /// Hasta tener el código delante, con los mismos datos cada vez.
  Future<void> hastaElCodigo(
    WidgetTester t,
    _Acto acto, {
    String monto = '50',
  }) async {
    switch (acto) {
      case _Acto.retiro:
        await llegarAlCodigo(t, monto: monto);
      case _Acto.transferencia:
        await teclearMonto(t, monto);
        await t.enterText(find.byType(TextField).at(1), 'maria.lopez');
        await t.enterText(find.byType(TextField).at(2), 'Almuerzo');
        await t.pump();
        await t.tap(find.widgetWithText(FilledButton, 'Transferir'));
        await asentar(t);
        await t.tap(find.text('Confirmar transferencia'));
        await asentar(t);
      case _Acto.qr:
        await t.tap(find.byKey(const ValueKey('pagar-qr')));
        await asentar(t);
    }
  }

  /// El código queda verificándose: el indicador gira y no hay un «quieto» que esperar.
  Future<void> avanzar(WidgetTester t) async {
    for (var i = 0; i < 12; i++) {
      await t.pump(const Duration(milliseconds: 100));
    }
  }

  Future<void> dejarVerificando(WidgetTester t) async {
    await hastaElCodigo(t, _Acto.retiro);
    await t.enterText(
      find
          .descendant(
            of: find.byType(CampoOTP),
            matching: find.byType(TextField),
          )
          .first,
      '123456',
    );
    await avanzar(t);
    expect(verificacion, isNull, reason: 'el servidor ya tiene el código');
  }

  Future<void> hacer(WidgetTester t, _Acto acto, {String monto = '50'}) async {
    await hastaElCodigo(t, acto, monto: monto);
    await escribirCodigo(t);
  }

  String claveLigada(Map<String, dynamic> desafio) =>
      (desafio['ligadura'] as Map)['claveIdempotencia'] as String;

  for (final acto in _Acto.values) {
    group(acto.name, () {
      testWidgets(
        'no llegó, se cierra la app y se hace de nuevo: la misma clave y un código nuevo ligado a ella',
        (t) async {
          red = _Red.seCortaAntes;
          await abrir(t, acto);
          await hacer(t, acto);
          await cerrar(t);

          red = _Red.bien;
          ahora = ahora.add(const Duration(minutes: 2));
          await abrir(t, acto);
          expect(find.text('Tu operación anterior no se hizo'), findsOneWidget);
          await t.tap(find.text('Seguir'));
          await asentar(t);
          await hacer(t, acto);
          expect(claves, hasLength(2));
          expect(claves.toSet(), hasLength(1));
          expect(desafios.map(claveLigada).toSet(), {claves.first});
          expect(desafios, hasLength(2));
          expect(hechas, hasLength(1));
        },
      );

      testWidgets(
        'cerrarla otra vez antes de repetir tampoco cambia la clave',
        (t) async {
          red = _Red.seCortaAntes;
          await abrir(t, acto);
          await hacer(t, acto);
          await cerrar(t);
          red = _Red.bien;
          ahora = ahora.add(const Duration(minutes: 2));
          await abrir(t, acto);
          await cerrar(t);
          await abrir(t, acto);
          expect(find.textContaining('operación anterior'), findsNothing);
          await hacer(t, acto);
          expect(claves.toSet(), hasLength(1));
          expect(hechas, hasLength(1));
        },
      );

      testWidgets(
        'el servidor la hizo pero no la muestra: repetirla devuelve la primera, sin mover plata',
        (t) async {
          red = _Red.seCortaDespues;
          await abrir(t, acto);
          await hacer(t, acto);
          await cerrar(t);
          red = _Red.bien;
          listasAtrasadas = true;
          ahora = ahora.add(const Duration(minutes: 2));
          await abrir(t, acto);
          await t.tap(find.text('Seguir'));
          await asentar(t);
          await hacer(t, acto);
          expect(claves, hasLength(2));
          expect(hechas, hasLength(1));
        },
      );

      testWidgets('sí se hizo: lo dice, no la repite, y otra igual es otra', (
        t,
      ) async {
        red = _Red.seCortaDespues;
        await abrir(t, acto);
        await hacer(t, acto);
        await cerrar(t);
        red = _Red.bien;
        ahora = ahora.add(const Duration(minutes: 20));
        await abrir(t, acto);
        expect(find.text('Tu operación anterior sí se hizo'), findsOneWidget);
        expect(claves, hasLength(1));
        await t.tap(find.text('Seguir'));
        await asentar(t);
        ahora = ahora.add(const Duration(minutes: 1));
        await hacer(t, acto);
        expect(claves.toSet(), hasLength(2));
      });

      testWidgets('sin red al volver no deja hacer otra', (t) async {
        red = _Red.seCortaDespues;
        await abrir(t, acto);
        await hacer(t, acto);
        await cerrar(t);
        red = _Red.caida;
        ahora = ahora.add(const Duration(minutes: 5));
        await abrir(t, acto);
        expect(find.textContaining('Todavía no sabemos'), findsOneWidget);
        expect(claves, hasLength(1));
      });

      testWidgets('la de otra persona en el mismo teléfono no se retoma', (
        t,
      ) async {
        red = _Red.seCortaAntes;
        await abrir(t, acto);
        await hacer(t, acto);
        await cerrar(t);
        red = _Red.bien;
        await abrir(t, acto, usuario: _beto);
        expect(find.textContaining('operación anterior'), findsNothing);
        await hacer(t, acto);
        expect(claves.toSet(), hasLength(2));
      });
    });
  }

  testWidgets('retiro: con otro importe es otro', (t) async {
    red = _Red.seCortaAntes;
    await abrir(t, _Acto.retiro);
    await hacer(t, _Acto.retiro);
    await cerrar(t);
    red = _Red.bien;
    ahora = ahora.add(const Duration(minutes: 2));
    await abrir(t, _Acto.retiro);
    await t.tap(find.text('Seguir'));
    await asentar(t);
    await hacer(t, _Acto.retiro, monto: '51');
    expect(claves.toSet(), hasLength(2));
  });

  testWidgets('retiro: el banco lo rechazó → pedirlo de nuevo es otro', (
    t,
  ) async {
    red = _Red.seCortaDespues;
    await abrir(t, _Acto.retiro);
    await hacer(t, _Acto.retiro);
    await cerrar(t);
    red = _Red.bien;
    estadoDelRetiro = 'RECHAZADA';
    ahora = ahora.add(const Duration(minutes: 2));
    await abrir(t, _Acto.retiro);
    expect(find.text('Tu operación anterior no se hizo'), findsOneWidget);
    await t.tap(find.text('Seguir'));
    await asentar(t);
    await hacer(t, _Acto.retiro);
    expect(claves.toSet(), hasLength(2));
  });

  testWidgets(
    'retiro en duda sin cerrar: no se cambia el importe y reintentar es el mismo, sin otro código',
    (t) async {
      red = _Red.seCortaDespues;
      await abrir(t, _Acto.retiro);
      await hacer(t, _Acto.retiro);
      expect(find.text('No sabemos si el retiro se pidió'), findsOneWidget);
      red = _Red.bien;
      await t.tap(find.text('Reintentar el retiro'));
      await t.tap(find.text('Reintentar el retiro'), warnIfMissed: false);
      await asentar(t);
      expect(claves, hasLength(2));
      expect(hechas, hasLength(1));
      expect(desafios, hasLength(1));
      expect(await telefono.leer('operacion_en_duda_$_ana'), isNull);
    },
  );

  testWidgets(
    'retiro: salir en duda y volver sin cerrar la app deja repetirlo, con la misma clave',
    (t) async {
      red = _Red.seCortaAntes;
      await abrir(t, _Acto.retiro);
      await hacer(t, _Acto.retiro);
      final navegador = t.state<NavigatorState>(find.byType(Navigator).first);
      navegador
          .pushReplacement(
            MaterialPageRoute<void>(builder: (_) => const Scaffold()),
          )
          .ignore();
      await asentar(t);
      red = _Red.bien;
      ahora = ahora.add(const Duration(minutes: 2));
      navegador
          .pushReplacement(
            MaterialPageRoute<void>(
              builder: (_) => const PantallaRetirar(cuentaId: _cuenta),
            ),
          )
          .ignore();
      await asentar(t);
      await t.tap(find.text('Seguir'));
      await asentar(t);
      await hacer(t, _Acto.retiro);
      expect(claves, hasLength(2));
      expect(claves.toSet(), hasLength(1));
      expect(hechas, hasLength(1));
    },
  );

  for (final otro in const ['50', '80']) {
    testWidgets(
      'retiro: el código contestado después de salir y volver no manda nada (importe $otro)',
      (t) async {
        final espera = verificacion = Completer<void>();
        await abrir(t, _Acto.retiro);
        await dejarVerificando(t);
        expect(claves, isEmpty);
        final navegador = t.state<NavigatorState>(find.byType(Navigator).first);
        navegador
            .pushReplacement(
              MaterialPageRoute<void>(builder: (_) => const Scaffold()),
            )
            .ignore();
        await asentar(t);
        navegador
            .pushReplacement(
              MaterialPageRoute<void>(
                builder: (_) => const PantallaRetirar(cuentaId: _cuenta),
              ),
            )
            .ignore();
        await asentar(t);
        if (find.text('Seguir').evaluate().isNotEmpty) {
          await t.tap(find.text('Seguir'));
          await asentar(t);
        }
        await teclearMonto(t, otro);
        await t.pump();
        espera.complete();
        await asentar(t);
        expect(claves, isEmpty, reason: 'nadie tocó nada en esta visita');
        expect(hechas, isEmpty);
        expect(find.text('Ver cuánto recibís'), findsOneWidget);

        // Y retirarlo ahora pide otro código y sale una vez.
        await t.tap(find.widgetWithText(FilledButton, 'Ver cuánto recibís'));
        await asentar(t);
        await t.tap(
          find.widgetWithText(FilledButton, 'Confirmar con tu segundo factor'),
        );
        await asentar(t);
        await escribirCodigo(t);
        expect(desafios, hasLength(2));
        expect(claves, hasLength(1));
        expect(hechas, hasLength(1));
      },
    );
  }

  testWidgets(
    'retiro: cambiar el importe mientras se verifica el código no manda ninguno de los dos',
    (t) async {
      final espera = verificacion = Completer<void>();
      await abrir(t, _Acto.retiro);
      await dejarVerificando(t);
      await teclearMonto(t, '80');
      await t.pump();
      espera.complete();
      await asentar(t);
      expect(claves, isEmpty);
      expect(hechas, isEmpty);
      expect(find.text('Ver cuánto recibís'), findsOneWidget);
    },
  );

  testWidgets('lo guardado no lleva la evidencia ni el código', (t) async {
    red = _Red.seCortaAntes;
    await abrir(t, _Acto.retiro);
    await hacer(t, _Acto.retiro);
    final texto = await telefono.leer('operacion_en_duda_$_ana');
    expect(texto, isNotNull);
    expect(texto, isNot(contains(evidenciaDePrueba)));
    expect(texto, isNot(contains('123456')));
    expect(jsonDecode(texto!), containsPair('mandada', true));
  });

  testWidgets('pasado un día, lo apartado ya no se retoma', (t) async {
    red = _Red.seCortaAntes;
    await abrir(t, _Acto.retiro);
    await hacer(t, _Acto.retiro);
    await cerrar(t);
    red = _Red.bien;
    ahora = ahora.add(const Duration(minutes: 2));
    await abrir(t, _Acto.retiro);
    await cerrar(t);
    ahora = ahora.add(const Duration(hours: 25));
    await abrir(t, _Acto.retiro);
    await hacer(t, _Acto.retiro);
    expect(claves.toSet(), hasLength(2));
    expect(await telefono.leer('operacion_por_repetir_$_ana'), isNull);
  });
}
