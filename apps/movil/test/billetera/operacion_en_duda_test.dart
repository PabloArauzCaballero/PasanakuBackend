import 'dart:convert';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/dominio/cu10_seguimiento_de_recarga.dart'
    show ahoraProvider;
import 'package:aportaya_movil/dominio/cu12_cobro_por_qr.dart';
import 'package:aportaya_movil/dominio/operacion_en_duda.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_pagar_qr.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';
import '../rendimiento/red_simulada.dart' show sesionConUsuario;

/// H7.S1.M4 · cerrar la app con un pago en duda y volver a abrirla no paga dos veces. «Cerrar»
/// destruye TODO lo que vive en memoria (árbol, proveedores y claves): solo queda el almacén del
/// teléfono. El servidor es un DOBLE declarado que anota cada pago en el libro y **ejecuta aunque
/// falte la evidencia**, como con el segundo factor apagado: volver a entrar no puede mandar nada.
/// Datos SINTÉTICOS.
const _cuenta = '334cc0fa-e284-49fa-82e3-7570015d12af';
const _qr = '51759af8-db57-446a-875d-dc16e2ccd3f6';
const _ana = 'b8000000-0000-4000-8000-0000000000a1';
const _beto = 'b8000000-0000-4000-8000-0000000000b2';
final _contenido = 'PSNK1.${'a' * 22}.${'B' * 22}';

Map<String, dynamic> _bs(String m) => {'monto': m, 'moneda': 'BOB'};

Map<String, dynamic> _salida(DateTime cuando, {String monto = '45.00'}) => {
  'id': '00000000-0000-4000-8000-000000000001',
  'saldoDisponiblePosterior': _bs('305.00'),
  'saldoRetenidoPosterior': _bs('0.00'),
  'sentido': 'DEBITO',
  'monto': _bs(monto),
  'glosa': 'Pago en un negocio',
  'registradoEn': cuando.toUtc().toIso8601String(),
};

enum _Corte {
  no,

  /// El servidor paga, pero la respuesta no llega.
  despuesDePagar,

  /// El pedido no llega al servidor.
  antesDePagar,

  /// Nunca hay respuesta: la app se cierra esperando.
  colgado,

  /// No llega nada, ni las lecturas.
  sinRed,

  /// Contesta otra cosa, que no habla del pago (sesión vencida).
  sinSesion,
}

void main() {
  late AlmacenEnMemoria telefono;
  late Map<String, Map<String, dynamic>> cobros;
  late List<Map<String, dynamic>> recibidos;
  late _Corte corte;
  late DateTime ahora;
  late List<Map<String, dynamic>> libro;

  setUp(() {
    telefono = AlmacenEnMemoria();
    cobros = {};
    recibidos = [];
    libro = [];
    corte = _Corte.no;
    ahora = DateTime.utc(2026, 12, 25, 15);
  });

  Future<String?> guardado([String usuario = _ana]) =>
      telefono.leer('operacion_en_duda_$usuario');

  void pagos(RequestOptions o, RequestInterceptorHandler h) {
    final cuerpo = Map<String, dynamic>.from(
      (o.data is String ? jsonDecode(o.data as String) : o.data) as Map,
    );
    final clave = o.headers['Idempotency-Key'] as String;
    recibidos.add(cuerpo);
    final sinRed = DioException.connectionError(
      requestOptions: o,
      reason: 'corte del doble',
    );
    if (corte == _Corte.antesDePagar || corte == _Corte.sinRed) {
      return h.reject(sinRed, true);
    }
    if (corte == _Corte.colgado) return;
    if (corte == _Corte.sinSesion) {
      return h.reject(
        DioException.badResponse(
          statusCode: 403,
          requestOptions: o,
          response: Response(
            requestOptions: o,
            statusCode: 403,
            data: {'codigo': 'AP-SEG-01', 'mensaje': 'x', 'trazaId': 't'},
          ),
        ),
        true,
      );
    }
    if (!cobros.containsKey(clave)) {
      cobros[clave] = {
        'transaccionId': '9be3b38c-85f5-4020-8e16-e3ac21d903ac',
        'qrId': _qr,
        'monto': _bs('45.00'),
        'destinatario': '****4321',
        'saldoDespues': _bs('305.00'),
        'pagadoEn': '2026-12-25T15:00:00Z',
      };
      libro.insert(0, _salida(ahora));
    }
    if (corte == _Corte.despuesDePagar) return h.reject(sinRed, true);
    h.resolve(
      Response(requestOptions: o, statusCode: 201, data: cobros[clave]),
    );
  }

  void movimientos(RequestOptions o, RequestInterceptorHandler h) {
    if (corte == _Corte.sinRed) {
      return h.reject(
        DioException.connectionError(requestOptions: o, reason: 'corte'),
        true,
      );
    }
    if (corte == _Corte.sinSesion) {
      return h.reject(
        DioException.badResponse(
          statusCode: 403,
          requestOptions: o,
          response: Response(
            requestOptions: o,
            statusCode: 403,
            data: {'codigo': 'AP-SEG-01', 'mensaje': 'x', 'trazaId': 't'},
          ),
        ),
        true,
      );
    }
    h.resolve(
      Response(
        requestOptions: o,
        statusCode: 200,
        data: {'cuentaId': _cuenta, 'movimientos': libro},
      ),
    );
  }

  Future<void> abrirLaApp(WidgetTester t, {String usuario = _ana}) async {
    t.view.physicalSize = const Size(412, 1200);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) => switch (o.path) {
          '/billetera/qr/pagos' => pagos(o, h),
          '/billetera/$_cuenta/movimientos' => movimientos(o, h),
          _ => h.next(o),
        },
      ),
    );
    conSegundoFactor(adaptador, ahora: ahora);
    adaptador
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
          'alCorteDe': '2026-12-25T12:00:00Z',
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
          'monto': _bs('45.00'),
        }),
      );
    final sesion = await sesionConUsuario(usuario);
    await t.pumpWidget(
      KeyedSubtree(
        key: UniqueKey(),
        child: conApp(
          const PantallaPagarQr(),
          dio: dio,
          movimientoReducido: true,
          almacen: telefono,
          extra: [
            sesionProvider.overrideWithValue(sesion),
            ahoraProvider.overrideWithValue(() => ahora),
          ],
        ),
      ),
    );
    ProviderScope.containerOf(
      t.element(find.byType(PantallaPagarQr)),
    ).read(qrPorPagarProvider.notifier).tomar(_contenido);
    await asentar(t);
  }

  Future<void> cerrarLaApp(WidgetTester t) async {
    await t.pumpWidget(const SizedBox.shrink());
    await t.pump();
  }

  final pagar = find.byKey(const ValueKey('pagar-qr'));

  Future<void> pagarConCodigo(WidgetTester t) async {
    await t.tap(pagar);
    await asentar(t);
    await escribirCodigo(t);
  }

  testWidgets('correcto: un pago que terminó bien no deja nada en duda', (
    t,
  ) async {
    await abrirLaApp(t);
    await pagarConCodigo(t);
    expect(find.text('Pago hecho'), findsOneWidget);
    expect(await guardado(), isNull);
  });

  testWidgets(
    'correcto: el pago salió, se cortó y se cerró la app → al volver dice que se hizo; no paga de nuevo',
    (t) async {
      corte = _Corte.despuesDePagar;
      await abrirLaApp(t);
      await pagarConCodigo(t);
      expect(find.text('No sabemos si el pago salió'), findsOneWidget);
      expect(await guardado(), isNotNull);
      await cerrarLaApp(t);

      corte = _Corte.no;
      ahora = ahora.add(const Duration(minutes: 2));
      await abrirLaApp(t);
      expect(find.text('Tu operación anterior sí se hizo'), findsOneWidget);
      expect(find.textContaining('45,00'), findsOneWidget);
      expect(pagar, findsNothing, reason: 'primero se cuenta cómo terminó');
      expect(cobros, hasLength(1));
      expect(recibidos, hasLength(1), reason: 'comprobar solo lee');
      expect(await guardado(), isNull);
      await t.tap(find.text('Seguir'));
      await asentar(t);
      expect(pagar, findsOneWidget);
    },
  );

  testWidgets(
    'correcto: el pago nunca llegó → al volver dice que no se hizo y deja pagar, una vez',
    (t) async {
      corte = _Corte.antesDePagar;
      await abrirLaApp(t);
      await pagarConCodigo(t);
      await cerrarLaApp(t);

      corte = _Corte.no;
      ahora = ahora.add(const Duration(minutes: 2));
      await abrirLaApp(t);
      expect(find.text('Tu operación anterior no se hizo'), findsOneWidget);
      expect(cobros, isEmpty);
      await t.tap(find.text('Seguir'));
      await asentar(t);
      await pagarConCodigo(t);
      expect(find.text('Pago hecho'), findsOneWidget);
      expect(cobros, hasLength(1));
    },
  );

  testWidgets(
    'límite: se cierra esperando la respuesta → ya estaba guardada, sin la evidencia ni el código',
    (t) async {
      corte = _Corte.colgado;
      await abrirLaApp(t);
      await t.tap(pagar);
      await asentar(t);
      await t.enterText(
        find
            .descendant(
              of: find.byType(CampoOTP),
              matching: find.byType(TextField),
            )
            .first,
        '123456',
      );
      // Sin esperar a que se quede quieta: la respuesta no llega nunca.
      for (var i = 0; i < 5; i++) {
        await t.pump(const Duration(milliseconds: 100));
      }
      expect(recibidos, hasLength(1));
      final texto = await guardado();
      expect(texto, isNotNull);
      expect(texto, isNot(contains(evidenciaDePrueba)));
      expect(texto, isNot(contains('123456')));
      await cerrarLaApp(t);
    },
  );

  /// El almacén baja a disco en diferido: matar el proceso en el instante del pago pierde lo
  /// último que se escribió, pero no lo que se anotó al pedir el código.
  testWidgets(
    'límite: la app muere al pagar sin que baje la última escritura → igual se sabe que se hizo',
    (t) async {
      await abrirLaApp(t);
      await t.tap(pagar);
      await asentar(t);
      final antesDeMandar = await guardado();
      expect(recibidos, isEmpty);
      expect(antesDeMandar, contains('"mandada":false'));
      corte = _Corte.despuesDePagar;
      await escribirCodigo(t);
      expect(cobros, hasLength(1));
      await cerrarLaApp(t);
      await telefono.guardar('operacion_en_duda_$_ana', antesDeMandar!);

      corte = _Corte.no;
      ahora = ahora.add(const Duration(minutes: 2));
      await abrirLaApp(t);
      expect(find.text('Tu operación anterior sí se hizo'), findsOneWidget);
      expect(cobros, hasLength(1));
    },
  );

  testWidgets(
    'límite: la app muere escribiendo el código → al volver dice que quedó sin confirmar y deja empezar de nuevo',
    (t) async {
      await abrirLaApp(t);
      await t.tap(pagar);
      await asentar(t);
      final antesDeMandar = await guardado();
      await cerrarLaApp(t);
      await telefono.guardar('operacion_en_duda_$_ana', antesDeMandar!);

      ahora = ahora.add(const Duration(minutes: 2));
      await abrirLaApp(t);
      expect(
        find.text('Tu operación anterior quedó sin confirmar'),
        findsOneWidget,
      );
      expect(await guardado(), isNull);
      await t.tap(find.text('Seguir'));
      await asentar(t);
      await pagarConCodigo(t);
      expect(cobros, hasLength(1));
    },
  );

  testWidgets(
    'correcto: volver sin pagar o salir de la pantalla borra lo anotado',
    (t) async {
      await abrirLaApp(t);
      await t.tap(pagar);
      await asentar(t);
      expect(await guardado(), isNotNull);
      await t.tap(find.text('Volver sin pagar'));
      await asentar(t);
      expect(await guardado(), isNull);
      await t.tap(pagar);
      await asentar(t);
      expect(await guardado(), isNotNull);
      await cerrarLaApp(t);
      await asentar(t);
      expect(await guardado(), isNull);
      expect(recibidos, isEmpty);
    },
  );

  testWidgets(
    'límite: recién mandado, «no la tengo» no alcanza; pasado el margen sí',
    (t) async {
      corte = _Corte.antesDePagar;
      await abrirLaApp(t);
      await pagarConCodigo(t);
      await cerrarLaApp(t);

      corte = _Corte.no;
      ahora = ahora.add(const Duration(seconds: 20));
      await abrirLaApp(t);
      expect(find.textContaining('Todavía no sabemos'), findsOneWidget);
      expect(pagar, findsNothing);
      expect(await guardado(), isNotNull);

      ahora = ahora.add(const Duration(seconds: 60));
      await t.tap(find.text('Comprobar de nuevo'));
      await asentar(t);
      expect(find.text('Tu operación anterior no se hizo'), findsOneWidget);
    },
  );

  testWidgets(
    'inválido: al volver sigue sin red → no deja pagar; recién al día ofrece seguir',
    (t) async {
      corte = _Corte.despuesDePagar;
      await abrirLaApp(t);
      await pagarConCodigo(t);
      await cerrarLaApp(t);

      corte = _Corte.sinRed;
      ahora = ahora.add(const Duration(hours: 1));
      await abrirLaApp(t);
      expect(find.textContaining('Todavía no sabemos'), findsOneWidget);
      expect(pagar, findsNothing);
      expect(find.text('Ya los miré, seguir'), findsNothing);
      await cerrarLaApp(t);

      ahora = ahora.add(const Duration(hours: 24));
      await abrirLaApp(t);
      await t.tap(find.text('Ya los miré, seguir'));
      await asentar(t);
      expect(pagar, findsOneWidget);
      expect(await guardado(), isNull);
    },
  );

  testWidgets(
    'inválido: otra persona en el mismo teléfono no ve la duda ajena',
    (t) async {
      corte = _Corte.antesDePagar;
      await abrirLaApp(t);
      await pagarConCodigo(t);
      await cerrarLaApp(t);
      corte = _Corte.no;
      await abrirLaApp(t, usuario: _beto);
      expect(find.textContaining('operación anterior'), findsNothing);
      expect(pagar, findsOneWidget);
      expect(await guardado(), isNotNull);
    },
  );

  testWidgets(
    'inválido: sale con el pago en duda, vuelve y responden 403 → sigue en duda, no «no se hizo»',
    (t) async {
      corte = _Corte.despuesDePagar;
      await abrirLaApp(t);
      await pagarConCodigo(t);
      await cerrarLaApp(t);

      corte = _Corte.sinSesion;
      ahora = ahora.add(const Duration(minutes: 5));
      await abrirLaApp(t);
      expect(find.textContaining('Todavía no sabemos'), findsOneWidget);
      expect(find.textContaining('no se hizo'), findsNothing);
      expect(pagar, findsNothing);
      expect(await guardado(), isNotNull);

      corte = _Corte.no;
      await t.tap(find.text('Comprobar de nuevo'));
      await asentar(t);
      expect(find.text('Tu operación anterior sí se hizo'), findsOneWidget);
      expect(cobros, hasLength(1));
    },
  );

  testWidgets(
    'inválido: se cerró escribiendo el código → al volver NO se ejecuta lo que nadie confirmó',
    (t) async {
      await abrirLaApp(t);
      await t.tap(pagar);
      await asentar(t);
      final antesDeMandar = await guardado();
      expect(antesDeMandar, contains('"mandada":false'));
      await cerrarLaApp(t);
      await telefono.guardar('operacion_en_duda_$_ana', antesDeMandar!);

      ahora = ahora.add(const Duration(minutes: 2));
      await abrirLaApp(t);
      expect(recibidos, isEmpty);
      expect(cobros, isEmpty);
      expect(libro, isEmpty);
      expect(find.textContaining('quedó sin confirmar'), findsOneWidget);
    },
  );

  Future<void> conDudaDeHace(Duration hace) => telefono.guardar(
    'operacion_en_duda_$_ana',
    OperacionEnDuda(
      ruta: '/billetera/qr/pagos',
      cuerpo: {'cuentaOrigenId': _cuenta, 'monto': _bs('45.00')},
      clave: _cuenta,
      desde: ahora.subtract(hace),
    ).texto,
  );

  testWidgets(
    'límite: un pago igual pero ANTERIOR, o de otro importe, no es esta operación',
    (t) async {
      libro = [
        _salida(ahora.subtract(const Duration(minutes: 1)), monto: '45.01'),
        _salida(ahora.subtract(const Duration(minutes: 9))),
      ];
      await conDudaDeHace(const Duration(minutes: 5));
      await abrirLaApp(t);
      expect(find.text('Tu operación anterior no se hizo'), findsOneWidget);
      expect(recibidos, isEmpty);
    },
  );

  testWidgets(
    'límite: la lista vino llena y no llega hasta ese momento → no se afirma que no se hizo',
    (t) async {
      libro = [
        for (var i = 0; i < 100; i++)
          _salida(ahora.subtract(Duration(seconds: i)), monto: '1.00'),
      ];
      await conDudaDeHace(const Duration(minutes: 5));
      await abrirLaApp(t);
      expect(find.textContaining('Todavía no sabemos'), findsOneWidget);
      expect(pagar, findsNothing);
      expect(await guardado(), isNotNull);
    },
  );
}
